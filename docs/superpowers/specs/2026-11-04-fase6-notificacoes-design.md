# Fase 6 — Notificações (aplicação e email)

**Data:** 2026-11-04 · **Estado:** aprovado pelo utilizador (2026-11-04) · **Migração:** V15

## Objetivo

1. Cada utilizador recebe **avisos na aplicação** (sino) sobre o que lhe diz respeito nas candidaturas, documentos, estágio, avaliação e estágio externo, **em tempo real** (SSE).
2. Os avisos **importantes** (que pedem ação ou têm prazo) seguem também por **email**.
3. As **credenciais** (senha temporária e link de ativação da empresa) passam a ir por email; só aparecem na resposta da API se o email falhar.

## Decisões (com as alternativas)

| Decisão | Escolhido | Alternativas afastadas e porquê |
|---|---|---|
| Serviço de email | **SMTP padrão (Spring Mail) com Gmail** e senha de aplicação | **Brevo**: mesmo código SMTP, exige conta e verificação; fica como troca fácil (só `.env`). **EmailJS**: feito para o browser, no backend obriga à API REST com chave privada, ~200/mês, prende o código ao serviço. **Resend**: sem domínio próprio só envia para o dono da conta |
| Credenciais na resposta | **Só se o email falhar** (ou estiver desligado) | *Nunca*: um email falhado obrigaria a gerar nova senha. *Sempre*: a senha continuaria visível para quem cria a conta |
| Canais | **Aplicação para tudo; email só para o importante** | *Tudo nos dois*: emails a mais e o limite diário do Gmail (~500). *Preferências por utilizador*: mais trabalho no backend e no frontend, sem pedido real |
| Entrega na aplicação | **SSE (tempo real)** | *Consulta periódica (60 s)*: mais simples, mas com atraso |
| Ligação aos módulos | **Eventos internos do Spring** ouvidos depois do *commit* | *Chamadas diretas*: acopla todos os módulos, avisos de operações desfeitas, email lento atrasa a resposta. *Ler os históricos com um job*: atraso (anula o SSE) e nem tudo está no histórico |
| Envio dos emails dos avisos | **Fila na base** (`email_estado`) tratada por um job | `@Async` em memória: perde-se num reinício |

## Fora do âmbito

- Preferências de notificação por utilizador.
- Avisos de presenças validadas (seriam diários) e lembretes de prazos do relatório.
- Vários servidores do backend a partilhar ligações SSE (ver *Limitações*).
- O ajuste do frontend (sino, página de avisos, mensagem "enviado para…") — tem plano próprio no repositório do frontend.

---

## Parte 1 — Arquitetura e dados

### Peças do módulo `notificacao`

| Peça | Responsabilidade |
|---|---|
| `OuvinteEventos` | `@TransactionalEventListener(phase = AFTER_COMMIT)` sobre os eventos dos outros módulos; decide destinatários e texto; chama o `NotificacaoService` |
| `NotificacaoService` | Grava o aviso (transação nova), entrega-o ao `CanalTempoReal` e marca o email como `PENDENTE` se o tipo for importante; consulta e marcação como lido |
| `CanalTempoReal` | Ligações SSE abertas por utilizador (em memória), envio de `notificacao`, `contagem` e `ping` |
| `EnvioEmail` | Envio SMTP (`JavaMailSender`). Sem `spring.mail.host` fica **desligado** e responde "não enviado" sem erro |
| `FilaEmailJob` | A cada 30 s envia os avisos `PENDENTE` cuja próxima tentativa já chegou |
| `EntregaCredenciais` | Envio **imediato** das credenciais; devolve `true`/`false` |

### Eventos

Cada módulo publica *records* **curtos** com `ApplicationEventPublisher` dentro da sua transação: só ids (o objeto, o tipo do acontecimento e o **id do utilizador que fez a ação**, ou `null` se foi o sistema). Os eventos vivem num pacote `eventos` do módulo que os produz (por exemplo `candidaturas.eventos`); o módulo `notificacao` depende deles, nunca o contrário. O ouvinte lê o resto (destinatários, nome da vaga, empresa, datas) numa **transação nova** depois do *commit*.

Pontos centrais aproveitados: `HistoricoEstagios.registar` e `HistoricoAvaliacoes.registar` publicam um evento por linha de histórico; o ouvinte ignora os acontecimentos que não estão no catálogo.

### Tabela `notificacao` (V15)

| Coluna | Notas |
|---|---|
| `id` | |
| `destinatario_id` | FK `usuario`, obrigatório |
| `tipo` | `varchar(50)`, valor do enum `TipoNotificacao` |
| `titulo` (até 150), `mensagem` (até 500) | Texto já montado, em português |
| `link` | Caminho no frontend, até 300 (pode ser nulo) |
| `referencia` | Objeto do aviso, por exemplo `candidatura:42` (até 60, pode ser nulo); evita repetir `OFERTA_A_EXPIRAR` |
| `lida_em` | Nulo enquanto não lida |
| `criada_em` | |
| `email_estado` | `NAO_APLICAVEL`, `PENDENTE`, `ENVIADO`, `FALHOU` |
| `email_tentativas` | `smallint`, 0 por omissão |
| `email_proxima_tentativa` | Quando a fila pode tentar de novo (nulo se não aplicável) |

Índices: `(destinatario_id, lida_em, criada_em desc)` e um índice parcial em `email_proxima_tentativa` onde `email_estado = 'PENDENTE'`.

### Limpeza

Os avisos **lidos há mais de 90 dias** são apagados pelo job de limpeza de madrugada (o mesmo horário de `LimpezaAcessosJob`). Datas nos textos em hora de Luanda.

---

## Parte 2 — Catálogo de avisos

★ = também por email. "Empresa" = contas com papel `EMPRESA` dessa empresa. "Coordenação" = contas `INSTITUICAO` ativas da instituição.

### Candidaturas

| Tipo | Acontecimento | Destinatários |
|---|---|---|
| `CANDIDATURA_NOVA` | Estudante candidatou-se | Empresa |
| `ENTREVISTA_MARCADA` ★ | Entrevista marcada | Estudante |
| `OFERTA_RECEBIDA` ★ | Aprovado; oferta com prazo | Estudante |
| `OFERTA_A_EXPIRAR` ★ | Faltam menos de 24 h para o prazo | Estudante (uma vez por oferta) |
| `OFERTA_EXPIRADA` | O prazo terminou | Estudante e empresa |
| `CANDIDATURA_NAO_SELECIONADA` | Não selecionado ou reprovado | Estudante |
| `OFERTA_RESPONDIDA` | Confirmada, recusada ou desistência | Empresa |

`OFERTA_A_EXPIRAR` é criado por uma verificação **de hora a hora** (novo método no `ExpiracaoOfertasJob` ou job vizinho). Para não repetir, verifica se já existe um aviso desse tipo com a mesma `referencia` (`candidatura:<id>`).

### Documentos e empresas

| Tipo | Acontecimento | Destinatários |
|---|---|---|
| `DOCUMENTO_REJEITADO` ★ | Documento rejeitado (com o motivo) | Estudante |
| `DOCUMENTO_VALIDADO` | Documento validado (um aviso por lote) | Estudante |
| `EMPRESA_REGISTADA` | Nova empresa à espera de aprovação | Administradores (quem aprova empresas é o ADMIN) |

### Estágio

| Tipo | Acontecimento | Destinatários |
|---|---|---|
| `ESTAGIO_INICIADO` ★ | Estágio começou | Estudante, supervisor, orientador |
| `ORIENTADOR_ATRIBUIDO` | Orientador atribuído | O orientador |
| `SUPERVISOR_ATRIBUIDO` | Supervisor trocado | O novo supervisor |
| `ESTAGIO_ALTERADO` | Horário ou data de fim alterados | Estudante |
| `TAREFA_NOVA` | Nova tarefa (ou reaberta) | Estudante |
| `REGISTO_DEVOLVIDO` ★ | Registo diário devolvido (com o motivo) | Estudante |
| `FALTA_MARCADA` | Falta marcada | Estudante |
| `INTERRUPCAO_PEDIDA` | Pedido de interrupção | Coordenação |
| `INTERRUPCAO_RESPONDIDA` | Pedido aceite ou recusado | Quem pediu |
| `ESTAGIO_INTERROMPIDO` ★ | Estágio interrompido | Estudante |
| `ESTAGIO_CONCLUIDO` ★ | Estágio concluído | Estudante (★); orientador (só sino) |

### Avaliação e estágio externo

| Tipo | Acontecimento | Destinatários |
|---|---|---|
| `FICHA_SUBMETIDA` | Ficha da empresa submetida | Orientador |
| `RELATORIO_ENTREGUE` | Relatório final entregue | Orientador |
| `RELATORIO_COMENTADO` | Comentário no relatório intercalar | Estudante |
| `NOTA_FECHADA` ★ | Nota final fechada | Estudante |
| `EXTERNO_PEDIDO` | Novo pedido de estágio externo | Coordenação |
| `EXTERNO_RESPONDIDO` ★ | Pedido externo aprovado ou rejeitado | Estudante |

### Regras gerais

- **Quem fez a ação não recebe** o aviso dela (o destinatário igual ao autor é retirado).
- Uma conta **desativada** recebe o aviso no sino, mas **não** o email (`email_estado = NAO_APLICAVEL`).
- O email importante é decidido pelo `tipo` (e, para `ESTAGIO_CONCLUIDO`, pelo papel do destinatário).
- As ações em lote (validar vários documentos ou registos) geram **um aviso por estudante**, não um por item.

---

## Parte 3 — API e tempo real

Todas as rotas exigem autenticação (qualquer papel) e atuam **só sobre os avisos do próprio utilizador**.

| Verbo | Rota | Resposta |
|---|---|---|
| GET | `/api/notificacoes?apenasNaoLidas=false&page=0&size=20` | Página de `NotificacaoResponse`, mais recentes primeiro; `size` até 50 |
| GET | `/api/notificacoes/contagem` | `{ "naoLidas": 3 }` |
| PATCH | `/api/notificacoes/{id}/lida` | `204`; aviso de outro utilizador ou inexistente → `404` |
| PATCH | `/api/notificacoes/lidas` | `204`; marca todos como lidos |
| GET | `/api/notificacoes/stream` | `text/event-stream` |

`NotificacaoResponse`: `id`, `tipo`, `titulo`, `mensagem`, `link`, `lida` (boolean), `criadaEm`.

### SSE

- O frontend abre a ligação com `fetch` e o cabeçalho `Authorization: Bearer …` (o token **nunca** vai no URL). O backend usa `SseEmitter` numa rota autenticada normal.
- Ao ligar: evento `contagem` (`{ "naoLidas": n }`). Depois: `notificacao` (o mesmo JSON de `NotificacaoResponse`) a cada aviso novo, e `ping` a cada **25 s**.
- Duração máxima da ligação: **30 min**; o frontend volta a ligar com o token atual.
- Até **5 ligações por utilizador**; a sexta fecha a mais antiga.
- Ao voltar a ligar, o frontend pede `/contagem` e a lista: nada se perde, tudo está na base.
- A segurança precisa de deixar passar a resposta assíncrona do SSE (o despacho `ASYNC` não pode voltar a exigir autenticação nem dar erro depois de a resposta começar).

---

## Parte 4 — Email e credenciais

### Configuração

| Variável (`.env`) | Propriedade | Valor típico |
|---|---|---|
| `MAIL_HOST` | `spring.mail.host` | `smtp.gmail.com` (vazio = desligado) |
| `MAIL_PORT` | `spring.mail.port` | `587` |
| `MAIL_USERNAME` | `spring.mail.username` | a conta Gmail |
| `MAIL_PASSWORD` | `spring.mail.password` | **senha de aplicação** do Gmail |
| `APP_EMAIL_REMETENTE` | `app.email.remetente` | `Gestão de Estágios INSUTEC <conta@gmail.com>` |
| `FRONTEND_URL` (já existe) | `app.frontend.url` | `http://localhost:4200` |

STARTTLS obrigatório; tempos de ligação e de leitura de **10 s**. Dependência nova: `spring-boot-starter-mail`.

### Fila dos emails dos avisos

- O aviso ★ nasce com `email_estado = PENDENTE`, `email_proxima_tentativa = agora`.
- `FilaEmailJob` (cada 30 s) envia até 20 pendentes por ronda.
- Falha → `email_tentativas + 1` e nova tentativa após **1 min, 5 min, 30 min**; depois da **3.ª falha** fica `FALHOU`.
- Email desligado → os pendentes passam a `NAO_APLICAVEL` (não ficam presos na fila).
- O conteúdo: HTML simples (nome do INSUTEC, título, mensagem, botão para `app.frontend.url + link`) e versão só texto. Sem notas, documentos nem textos longos.

### Credenciais (envio imediato)

| Caso | Rota(s) atuais | O que vai por email |
|---|---|---|
| Criar conta | contas de ADMIN/INSTITUICAO, orientadores, supervisores | Senha temporária |
| Registar estudante | registo de estudantes | Senha temporária |
| Repor senha | repor senha | Nova senha temporária |
| Aprovar empresa / reenviar convite | `aprovarEmpresa`, `reenviarConvite` | Link de ativação |

- O envio acontece **depois do *commit*** da conta (no controller, depois de o serviço transacional devolver), para não enviar credenciais de uma conta que não ficou gravada.
- Email enviado → a resposta traz `senhaTemporaria: null` (ou `linkAtivacao: null`) e `credenciaisEnviadas: true`.
- Falha ou email desligado → a resposta traz a senha/o link como hoje e `credenciaisEnviadas: false`.
- O campo novo `credenciaisEnviadas` entra em `ContaCriadaResponse`, `SenhaRepostaResponse`, `EstudanteRegistadoResponse` e `EmpresaConviteResponse`.
- A senha **nunca** é escrita no log, nem em caso de erro.
- O método morto `EmpresaService.executarDepoisDoCommit` é retirado.

---

## Parte 5 — Falhas e testes

### Falhas

| Situação | Comportamento |
|---|---|
| Erro ao montar ou gravar um aviso | Log de erro; a operação original já está gravada e não é afetada |
| Ligação SSE quebrada | Retirada da lista; as outras continuam |
| Gmail recusa a autenticação | Log claro (sem a senha); os emails acabam em `FALHOU` |
| Operação desfeita (*rollback*) | Nenhum aviso (o ouvinte só corre depois do *commit*) |

### Testes

- **Unitários:** destinatários e textos de cada tipo; "quem fez não recebe"; conta desativada sem email; fila (tentativas e intervalos, desligado → `NAO_APLICAVEL`); canal SSE (5 ligações, ping, remoção das quebradas); `EntregaCredenciais` (enviado esconde, falha/desligado mostra).
- **Integração:** aviso só depois do *commit*; *rollback* não gera aviso; rotas só veem os avisos do próprio (404 para os de outro).
- **E2e** `scripts/e2e-fase6.sh`: candidatura → entrevista → oferta → confirmação → estágio iniciado → registo devolvido → concluído, verificando os avisos de cada pessoa, a contagem, marcar como lido, o bloqueio aos avisos de outros e o SSE com `curl -N`. Email desligado (sem servidor SMTP falso disponível offline).
- **Os scripts e2e e o `demo-dados.sh`** arrancam a aplicação com `--spring.mail.host=` (email desligado), para nunca enviarem emails reais mesmo com o Gmail configurado no `.env`.
- **Regressão:** os 10 e2e e os 757 testes unitários atuais continuam verdes; com o email desligado as respostas mantêm a senha, por isso os scripts atuais não mudam.

## Limitações (para o docs/07)

- As ligações SSE estão na memória de **uma** instância do backend. Com várias instâncias seria preciso um canal partilhado (por exemplo `LISTEN/NOTIFY` do PostgreSQL).
- O frontend tem de mostrar "Enviado para x@y" quando `credenciaisEnviadas = true` (plano do frontend).
- O limite do Gmail (~500/dia) chega para o INSUTEC; mudar para Brevo é só configuração.

## Documentação a atualizar

`docs/api/notificacoes.md` (novo), `docs/02` (as decisões acima, com alternativas), `docs/03`, `docs/04` (explicação), `docs/07` (estado e limitações) e o histórico.
