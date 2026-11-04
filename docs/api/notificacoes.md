# Notificações (Fase 6)

Avisos de cada utilizador (o "sino" da aplicação), em tempo real, e emails para o que é importante.

- Todas as rotas exigem token (qualquer papel) e só mostram **os avisos de quem pede**.
- Um aviso de outra pessoa responde **404**, para não revelar que existe.
- Quem fez a ação não recebe aviso dela (a empresa que marca a entrevista não é avisada da entrevista).

## Rotas

| Verbo | Rota | Resposta |
|---|---|---|
| GET | `/api/notificacoes?apenasNaoLidas=false&page=0&size=20` | Página de avisos, mais recentes primeiro. `size` vai até 50 (um valor maior fica 50) |
| GET | `/api/notificacoes/contagem` | `{ "naoLidas": 3 }` |
| PATCH | `/api/notificacoes/{id}/lida` | `204`. Aviso de outra pessoa ou inexistente → `404` |
| PATCH | `/api/notificacoes/lidas` | `204`. Marca todos como lidos |
| GET | `/api/notificacoes/stream` | Ligação em tempo real (`text/event-stream`), ver abaixo |

### Formato de um aviso

```json
{
  "id": 41,
  "tipo": "ENTREVISTA_MARCADA",
  "titulo": "Entrevista marcada",
  "mensagem": "Entrevista para «Backend Java» em 10/11/2026 09:30.",
  "link": "/estudante/candidaturas",
  "lida": false,
  "criadaEm": "2026-11-04T10:00:00Z"
}
```

`link` é o caminho do frontend a abrir ao clicar (pode ser `null`: abrir `/inicio`). As datas no texto estão na hora de Luanda.

## Tempo real (SSE)

O frontend abre a ligação com `fetch` e o cabeçalho `Authorization: Bearer …`, como nas outras rotas. O `EventSource` do browser não serve, porque não envia cabeçalhos, e o token **nunca** vai no URL.

| Evento | Quando | Dados |
|---|---|---|
| `contagem` | Logo ao ligar | `{ "naoLidas": n }` |
| `notificacao` | A cada aviso novo | O JSON de um aviso (acima) |
| `ping` | A cada 25 s | vazio. Serve para os proxies não fecharem a ligação |

- A ligação dura no máximo **30 min**; depois o frontend volta a ligar com o token atual.
- Cada utilizador pode ter até **5 ligações** (abas). A sexta fecha a mais antiga.
- Ao voltar a ligar, o frontend pede `/contagem` e a lista: nada se perde, os avisos estão na base.

```bash
curl -N -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/notificacoes/stream
# event:contagem
# data:{"naoLidas":2}
```

## Catálogo

★ = também por email.

| Tipo | Quem recebe | Quando |
|---|---|---|
| `CANDIDATURA_NOVA` | Empresa | Um estudante candidatou-se |
| `ENTREVISTA_MARCADA` ★ | Estudante | Entrevista marcada ou reagendada |
| `OFERTA_RECEBIDA` ★ | Estudante | Aprovado, com o prazo para responder |
| `OFERTA_A_EXPIRAR` ★ | Estudante | Faltam menos de 24 h para o prazo (uma vez por oferta) |
| `OFERTA_EXPIRADA` | Estudante e empresa | O prazo terminou |
| `CANDIDATURA_NAO_SELECIONADA` | Estudante | Não selecionado ou reprovado |
| `OFERTA_RESPONDIDA` | Empresa | Oferta confirmada, recusada ou desistência |
| `DOCUMENTO_REJEITADO` ★ | Estudante | Documento rejeitado (com o motivo) |
| `DOCUMENTO_VALIDADO` | Estudante | Documentos validados (um aviso por lote) |
| `EMPRESA_REGISTADA` | ADMIN | Empresa nova à espera de aprovação |
| `ESTAGIO_INICIADO` ★ | Estudante, supervisor, orientador | O estágio começou |
| `ORIENTADOR_ATRIBUIDO` | Orientador | Foi atribuído a um estágio |
| `SUPERVISOR_ATRIBUIDO` | Supervisor | Passou a supervisionar um estágio |
| `ESTAGIO_ALTERADO` | Estudante | Horário ou data de fim alterados |
| `TAREFA_NOVA` | Estudante | Tarefa nova ou reaberta |
| `REGISTO_DEVOLVIDO` ★ | Estudante | Registo diário devolvido (com o motivo) |
| `FALTA_MARCADA` | Estudante | Falta marcada |
| `INTERRUPCAO_PEDIDA` | Coordenação | Pedido de interrupção |
| `INTERRUPCAO_RESPONDIDA` | Quem pediu | Pedido aceite ou recusado |
| `ESTAGIO_INTERROMPIDO` ★ | Estudante | Estágio interrompido |
| `ESTAGIO_CONCLUIDO` ★ | Estudante (★), orientador (só sino) | Estágio concluído |
| `FICHA_SUBMETIDA` | Orientador | Ficha da empresa submetida |
| `RELATORIO_ENTREGUE` | Orientador | Relatório final entregue |
| `RELATORIO_COMENTADO` | Estudante | Comentário no relatório intercalar |
| `NOTA_FECHADA` ★ | Estudante | Nota final disponível |
| `EXTERNO_PEDIDO` | Coordenação | Pedido de estágio externo |
| `EXTERNO_RESPONDIDO` ★ | Estudante | Pedido externo aprovado ou rejeitado |

Uma conta desativada recebe o aviso no sino, mas não o email. Os avisos lidos há mais de 90 dias são apagados de madrugada.

## Credenciais por email

Criar conta (coordenação, orientador, supervisor), registar estudante, repor senha, aprovar empresa e reenviar convite enviam a senha temporária (ou o link de ativação) **por email** ao dono. As respostas ganharam o campo `credenciaisEnviadas`:

| `credenciaisEnviadas` | `senhaTemporaria` / `linkAtivacao` | Significado |
|---|---|---|
| `true` | `null` | Enviada por email para o `email` da resposta. O frontend mostra "Enviado para …" |
| `false` | preenchida | O email está desligado ou falhou: quem criou a conta entrega a senha, como antes |

```json
{ "id": 2, "nomeCompleto": "Coordenação", "email": "coord@insutec.ao", "papel": "INSTITUICAO",
  "senhaTemporaria": null, "credenciaisEnviadas": true }
```

## Email (configuração)

O email sai por SMTP com uma conta Gmail e uma **senha de aplicação** (nunca a senha normal da conta). No `.env`:

```properties
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=conta@gmail.com
MAIL_PASSWORD=abcdabcdabcdabcd     # senha de aplicação (16 letras)
APP_EMAIL_REMETENTE=Gestão de Estágios INSUTEC <conta@gmail.com>
```

1. Na conta Google: **Segurança** → ativar a **Verificação em dois passos**.
2. **Segurança** → **Senhas de aplicação** → criar uma ("Gestão de Estágios") e copiar as 16 letras para `MAIL_PASSWORD`.
3. Reiniciar a aplicação.

Sem `MAIL_HOST` o email fica **desligado**: nada sai e as senhas voltam a aparecer na resposta. Os scripts `scripts/e2e-*.sh` arrancam sempre com o email desligado.

Os emails dos avisos saem por uma fila na base (de 30 em 30 s, até 20 de cada vez). Se o envio falhar, o sistema tenta de novo ao fim de 1 e de 5 minutos; à terceira falha desiste (`FALHOU`). As credenciais saem logo, no próprio pedido. O limite do Gmail (cerca de 500 por dia) chega para o INSUTEC. Para mudar para o Brevo basta trocar `MAIL_HOST`, `MAIL_USERNAME` e `MAIL_PASSWORD`.

## Como testar

1. `bash scripts/e2e-fase6.sh`: percurso completo (33 passos), com o email desligado.
2. À mão: entrar como estudante e abrir `curl -N … /api/notificacoes/stream` noutro terminal. Como supervisor, criar uma tarefa: o evento `notificacao` aparece logo no primeiro terminal.
