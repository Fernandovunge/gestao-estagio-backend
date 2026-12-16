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
| `estagio` | Ao estudante, a cada mudança do seu estágio (supervisor ou orientador atribuído, preparado, horário, iniciado, concluído…) | `{ "id": 12 }`. Não é um aviso do sino: a página «O meu estágio» aberta volta a pedir o estágio |
| `compatibilidade` | Ao estudante, quando o vetor do seu perfil fica calculado (2026-12-16) | `{}`. Não é um aviso do sino: a página «Vagas» aberta volta a pedir as recomendações |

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
| `VAGA_ALTERADA` ★ | Estudantes com candidatura ativa na vaga | Alteração crítica de uma vaga publicada (Fase 4 C): "A vaga «Backend Java» da Tech Angola foi alterada: modalidade (Remoto → Presencial), título." |
| `DOCUMENTO_REJEITADO` ★ | Estudante | Documento rejeitado (com o motivo) |
| `DOCUMENTO_VALIDADO` | Estudante | Documentos validados (um aviso por lote) |
| `DOCUMENTO_PEDIDO` ★ | Estudantes (conta ativa) que ainda não o entregaram **e a quem o tipo se aplica** (`aplicaA`) | A coordenação criou um tipo obrigatório, mudou um para obrigatório, reativou um obrigatório ou **alargou** a quem se aplica. Email só a quem tem o estágio em preparação (o documento trava o início); os outros só no sino. Quem já recebeu o aviso desse tipo não o recebe outra vez; editar o nome não volta a avisar |
| `EMPRESA_REGISTADA` | ADMIN | Empresa nova à espera de aprovação |
| `ESTAGIO_INICIADO` ★ | Estudante, supervisor, orientador | O estágio começou |
| `ORIENTADOR_ATRIBUIDO` | Orientador; estudante | Foi atribuído a um estágio; ao estudante: «O seu orientador é …» |
| `SUPERVISOR_ATRIBUIDO` | Supervisor; estudante | Passou a supervisionar um estágio; ao estudante: «O seu supervisor passou a ser …» na troca e, quando a empresa prepara o estágio (não no externo), «O seu supervisor na … é …. O estágio começa a …» |
| `ESTAGIO_ALTERADO` | Estudante | Horário ou data de fim alterados |
| `PLANO_ALTERADO` | Estudante | A empresa (ou o orientador num externo) alterou o plano de atividades já formalizado (um aviso por gravação; na preparação não há aviso, porque o estagiário ainda não vê o plano; a V23 apagou os que tinham sido enviados antes desta regra) |
| `ATIVIDADE_PRAZO` ★ | Estudante | Faltam 2 dias ou menos para o prazo de uma atividade por submeter (uma vez; volta a poder ser enviado depois de um novo prazo) |
| `ATIVIDADE_SUBMETIDA` | Supervisor (orientador no externo) | O estagiário entregou uma atividade, ou uma nova versão ("Nova versão submetida") |
| `ATIVIDADE_DECIDIDA` ★ | Estudante | "Atividade concluída" (validada) ou "Atividade não validada", com o comentário |
| `ATIVIDADE_NAO_ENTREGUE` | Estudante e supervisor (orientador no externo) | O prazo passou sem entrega |
| `ATIVIDADE_NOVO_PRAZO` ★ | Estudante | O supervisor deu um novo prazo |
| `ATIVIDADE_CORRECAO` ★ | Estudante | O supervisor pediu correções (observações e prazo da nova versão) |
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
| `RELATORIO_SEMANAL` ★ | Responsável da empresa | Relatório semanal da semana anterior, com o PDF anexo (ver [relatorios.md](relatorios.md#envio-semanal-por-email-passo-2)) |
| `FALHA_SISTEMA` ★ | ADMIN ativos | Uma tarefa em segundo plano falhou; no máximo um por tipo de falha por hora; falhas de email só no sino (ver [falhas.md](falhas.md)) |
| `EXTERNO_PARA_AVALIAR` ★ | Orientador | Estágio externo já concluído aprovado: relatório para avaliar (2026-11-21) |
| `RELATORIO_DEVOLVIDO` ★ | Estudante | O orientador devolveu o relatório de um estágio concluído, com o motivo |
| `RELATORIO_REENVIADO` ★ | Orientador | O estudante enviou o relatório corrigido |
| `EMAIL_ALTERADO` | Dono da conta | O email de entrada mudou depois de confirmado pelo link (só sino; 2026-11-21) |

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

O email sai por SMTP pelo **Brevo** (plano gratuito: 300 emails por dia). Escolhido em 2026-11-05, depois de problemas com a senha de aplicação do Gmail. No `.env`:

```properties
MAIL_HOST=smtp-relay.brevo.com
MAIL_PORT=587
MAIL_USERNAME=xxxxxx@smtp-brevo.com     # login SMTP do Brevo (não é o seu email)
MAIL_PASSWORD=xsmtpsib-…                # chave SMTP do Brevo
APP_EMAIL_REMETENTE=Gestão de Estágios INSUTEC <remetente@exemplo.ao>
```

1. Criar a conta gratuita em brevo.com.
2. **Senders, Domains & Dedicated IPs → Senders**: acrescentar o email que aparece como remetente e confirmá-lo pelo email que o Brevo envia.
3. **SMTP & API → SMTP**: gerar uma **chave SMTP**. Na mesma página está o **login SMTP** (`…@smtp-brevo.com`).
4. Pôr os valores no `.env` (nunca vai para o git) e reiniciar a aplicação.

`APP_EMAIL_REMETENTE` é **obrigatório** com o Brevo: o login SMTP não serve como remetente, e o Brevo recusa enviar em nome de um remetente que não foi confirmado.

**Alternativa: Gmail.** `MAIL_HOST=smtp.gmail.com`, `MAIL_USERNAME` = o email da conta, `MAIL_PASSWORD` = uma **senha de aplicação** de 16 letras, sem espaços (Conta Google → Segurança → ativar a Verificação em dois passos → https://myaccount.google.com/apppasswords). Contas de escola ou empresa (Google Workspace) podem ter as senhas de aplicação bloqueadas pelo administrador. Erro `535 Username and Password not accepted` = utilizador ou senha errados.

Sem `MAIL_HOST` o email fica **desligado**: nada sai e as senhas voltam a aparecer na resposta. Os scripts `scripts/e2e-*.sh` arrancam sempre com o email desligado.

Os emails dos avisos saem por uma fila na base (de 30 em 30 s, até 20 de cada vez). Se o envio falhar, o sistema tenta de novo ao fim de 1 e de 5 minutos; à terceira falha desiste (`FALHOU`). As credenciais saem logo, no próprio pedido. O limite do Brevo (300 por dia) chega para o INSUTEC. Mudar de serviço é só mudar o `.env`: o código usa SMTP padrão.

## Como testar

1. `bash scripts/e2e-fase6.sh`: percurso completo (33 passos), com o email desligado.
2. À mão: abrir `curl -N … /api/notificacoes/stream` noutro terminal. Abrir o stream como supervisor e, como estudante, entregar uma atividade (`POST /api/atividades/{id}/submeter`): o evento `notificacao` (`ATIVIDADE_SUBMETIDA`) aparece logo no primeiro terminal.
