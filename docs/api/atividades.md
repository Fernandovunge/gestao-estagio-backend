# Plano de atividades

Desde 2026-11-15, as atividades do estagiário vêm do **plano de atividades da empresa**. Este plano **substitui as tarefas do supervisor**: as rotas `/api/tarefas/**` já não existem.

Neste fluxo:
- A **empresa** define o plano. Num estágio externo, quem o define é o **orientador**.
- O **estagiário** entrega cada atividade até ao prazo. Depois de submetida, a entrega **não se altera**.
- O **supervisor** valida ou rejeita a entrega. Num estágio externo, é o **orientador** que decide.

Specs:
- `gestao-estagios-fd/docs/superpowers/specs/2026-11-15-plano-atividades-design.md` — o plano original;
- `gestao-estagios-fd/docs/superpowers/specs/2026-11-16-plano-atividades-ajustado-design.md` — **ajustado ao documento de estruturação do INSUTEC** (migração V21): Plano Base com enquadramento, objetivos, competências e fases; Plano Base na vaga; formalização com justificação; tarefas como passos; "Em execução" e "Em correção"; três saídas na decisão.

A validação é sempre humana (supervisor; orientador no externo). **A IA não valida, aprova nem rejeita nada no plano.**

## Quem faz o quê

| Perfil | Pode |
|---|---|
| EMPRESA | Gerir os seus Planos Base (modelos) e escolher o da vaga. Aplicar um modelo na preparação. Gravar o plano (cabeçalho, fases e atividades) e as tarefas de cada estágio seu |
| ORIENTADOR | No **externo**: tudo o que a empresa e o supervisor fazem, sem modelos. Ler o plano dos outros estágios que orienta |
| ESTUDANTE | Ver o plano, "Começar", marcar tarefas, entregar e enviar nova versão quando em correção, abrir os anexos |
| SUPERVISOR | Ver o plano. **Detalhar as tarefas** e ajustar datas, orientações e responsável. Validar, pedir correções, não validar, dar novo prazo. Fila "Atividades por validar" |
| INSTITUICAO · ADMIN | Só leitura |

Fora do alcance de quem pede, a resposta é **404**.

## Estados

Os códigos mantêm-se desde a V19; as **etiquetas** seguem o documento de estruturação.

| Código | Etiqueta | Quando |
|---|---|---|
| `POR_SUBMETER` | Pendente | Criada, ou depois de um novo prazo sem trabalho começado |
| `EM_EXECUCAO` | Em execução | O estagiário marcou uma tarefa ou carregou em "Começar" (`iniciadaEm`) |
| `SUBMETIDA` | Aguarda validação | O estagiário entregou. A entrega fica fechada |
| `EM_CORRECAO` | Em correção | O supervisor pediu correções; o estagiário envia uma **nova versão** |
| `VALIDADA` | Concluída | O supervisor validou (`concluidaEm`) |
| `REJEITADA` | Rejeitada ("Não validar") | O supervisor não validou; comentário obrigatório com os próximos passos |
| `NAO_ENTREGUE` | Atrasada | O prazo passou sem entrega (tarefa automática de hora a hora); só o supervisor dá novo prazo |
| `CANCELADA` | Cancelada | Retirada do plano depois do início, com justificação |

"Ainda não entregues" = `POR_SUBMETER`, `EM_EXECUCAO`, `EM_CORRECAO`: só estas mudam no plano, recebem entrega e contam para os prazos e lembretes.

O **prazo** termina às **23:59 do dia do prazo, hora de Luanda**.

---

## Modelos da empresa — `/api/planos-modelo` (EMPRESA)

| Verbo | Rota | Faz |
|---|---|---|
| GET | `/api/planos-modelo?ativo=` | Os modelos da empresa (todos, ou só ativos/inativos), por nome |
| GET | `/api/planos-modelo/{id}` | Um modelo |
| POST | `/api/planos-modelo` | Cria (**201**) |
| PUT | `/api/planos-modelo/{id}` | Substitui o nome, a descrição e as atividades |
| POST | `/api/planos-modelo/{id}/desativar` · `/ativar` | Desativa ou reativa |

```json
{ "nome": "Desenvolvimento web — 8 semanas",
  "atividades": [ { "titulo": "Ambiente e repositório", "descricao": "…", "diaPrazo": 1 },
                  { "titulo": "Ecrã de login", "diaPrazo": 5 } ] }
```

**Regras:**
- O nome tem 3 a 120 caracteres, sem contar os espaços à volta (o mesmo para os títulos: 3 a 150). Um item nulo na lista dá 400.
- Há de 1 a 50 atividades. Cada título tem 3 a 150 caracteres e o `diaPrazo` vai de 1 a 366, contado a partir do início (dia 1 = data de início do estágio).
- A ordem das atividades é a da lista.
- Editar um modelo **não toca** nos estágios onde já foi aplicado.

**Erros:**
- 409 `Já existe um modelo ativo com este nome.` A comparação ignora maiúsculas e minúsculas, e o erro também acontece ao reativar.
- 404 `Modelo não encontrado.` quando o modelo é de outra empresa.

### Plano Base (2026-11-16)

O pedido aceita também (todos opcionais; o pedido antigo continua válido):
`departamento`, `regime`, `objetivoGeral`, `objetivosEspecificos[]` (≤ 10 × 300), `cursoIds[]` (informativos), `competencias[]` (nomes do catálogo), `fases[]` (`chave`, `nome`, `finalidade`), `confirmarCriticas`; e em cada atividade `faseChave`, `codigo` (por omissão A01, A02… pela ordem; único no plano), `competencias[]`, `orientacoes`, `diaInicio` (≤ `diaPrazo`), `resultadoEsperado`, `criterioConclusao`, `evidencia`. Desde a V32 (2026-12-09) a atividade do Plano Base não tem `objetivo` nem `responsavel`: quem acompanha só se sabe no estágio.

- Grava-se **incompleto** (etapa a etapa). A resposta traz `completo`, `avisos[]` (`Falta o objetivo geral.`, `O plano não tem atividades.`, `A atividade «X» não tem resultado esperado.`, `… critério de conclusão.`, `A fase «X» não tem atividades.`) e `vagas[]` (vagas publicadas que o mostram).
- Um plano usado numa vaga publicada: não se desativa (422 `Este plano está a ser usado em vagas publicadas.`) e tem de ficar completo (422 `O plano é mostrado em vagas publicadas e ficaria incompleto: …`).
- **Desde 2026-11-20** mudar um modelo usado em vagas publicadas **não é crítico** (o candidato não vê o plano): grava sem 409 nem avisos. Continua a ter de ficar completo. O modelo **não tem descrição** (removida na V22; um pedido com `descricao` recebe 400 `O campo «descricao» não existe neste pedido.`), e `confirmarCriticas` também deixou de existir.

## Quem vê o plano do estágio (2026-11-20)

O **estagiário só vê o plano depois de formalizado** (quando o estágio começa). Durante a preparação — e também num estágio **interrompido antes de começar** (sem `inicioEfetivo`), cujo plano nunca foi formalizado — o plano é interno da empresa:
- `GET /api/estagios/{id}/atividades` → `[]`;
- `GET /api/estagios/{id}/plano` → cabeçalho vazio (sem fases nem histórico);
- `GET /api/atividades/{id}` e os anexos → 404;
- começar, marcar tarefas e submeter → 404 `Atividade não encontrada.` (como se a atividade não existisse);
- os avisos `PLANO_ALTERADO` não lhe são enviados.

Os outros papéis não mudam.

## Plano de um estágio — cabeçalho (2026-11-16)

| Verbo | Rota | Acesso | Faz |
|---|---|---|---|
| GET | `/api/estagios/{id}/plano` | Quem vê o estágio | Enquadramento, objetivos, competências, `fases[]`, `formalizadoEm`, `modeloOrigemId` e `historico[]` (PLANO_APLICADO, FORMALIZADO, PLANO_ALTERADO) |
| PUT | `/api/estagios/{id}/plano` | EMPRESA; ORIENTADOR no externo | Grava o cabeçalho e as fases (`fases[]` com `id` mantém, sem `id` cria, as que faltam são apagadas e as atividades delas ficam em "Geral"); `justificacao` |

- **Aplicação automática:** quando a empresa define as datas pela primeira vez, se a vaga tem Plano Base e o estágio ainda não tem atividades, o plano é copiado (cabeçalho, fases e atividades com `dataInicioPrevista` e prazo calculados). Nada é substituído se já houver atividades.
- **Formalização:** quando o estágio começa (`formalizadoEm`). Os estágios que já estavam em curso na V21 ficaram formalizados na data de início.
- **Depois de formalizado, qualquer alteração** (cabeçalho, atividades, tarefas) pede `justificacao` (5–1000) → 422 `Indique a justificação da alteração.`; fica no histórico com autor e data.

## Plano de um estágio

| Verbo | Rota | Acesso |
|---|---|---|
| GET | `/api/estagios/{id}/atividades` | Quem vê o estágio |
| PUT | `/api/estagios/{id}/atividades` | EMPRESA; ORIENTADOR num externo |
| POST | `/api/estagios/{id}/atividades/aplicar-modelo` | EMPRESA, `{ "modeloId": 3 }` |

A resposta é a lista das atividades, ordenada por prazo:

```json
[ { "id": 7, "ordem": 1, "titulo": "Ecrã de login", "descricao": "…", "prazo": "2027-02-13",
    "estado": "SUBMETIDA", "submetidaEm": "…", "decisao": null, "comentario": null,
    "submissoes": 1, "motivoCancelamento": null } ]
```

Os campos `submetidaEm`, `decisao` e `comentario` dizem respeito à **última** entrega.

**Aplicar um modelo:**
- Só na preparação e com as datas definidas.
- Substitui o plano. Cada prazo é `dataInicio + diaPrazo − 1`. Um prazo que passe da data de fim fica como está e conta como pendência, para a empresa o ajustar.
- **Erros:**
  - 422 `Só é possível aplicar um modelo na preparação.`
  - 422 `Defina as datas de início e fim antes de aplicar um modelo.`
  - 422 `O modelo não está ativo.`

**Gravar o plano** (`PUT`) envia o plano completo: `{ "atividades": [ { "id": 7, "titulo": "…", "descricao": "…", "prazo": "…" }, { "titulo": "Nova", "prazo": "…" } ], "motivo": "…" }`. As atividades existentes vão com `id`; as novas vão sem ele.

- **Na preparação:** tudo é livre, e as atividades que faltam na lista são apagadas.
- **Em curso:**
  - Só se mudam as atividades `POR_SUBMETER`, e um prazo novo tem de ser hoje ou depois.
  - Uma atividade por submeter que falte na lista passa a `CANCELADA`, com o `motivo`.
  - As canceladas não precisam de vir na lista.
- Os prazos novos ou mudados têm de ficar dentro das datas do estágio.
- **Erros:**
  - 422 `O prazo está fora do período do estágio.`
  - 422 `O prazo deve ser hoje ou depois.`
  - 422 `Só é possível alterar atividades ainda não entregues.`
  - 422 `Indique a justificação da alteração.` (depois de o plano estar formalizado)
  - 422 `Atividade não encontrada neste plano.`
  - 422 `Defina as datas de início e fim antes de definir o plano.`
  - 422 `O estágio já terminou.` quando o estágio está concluído ou interrompido.
- O estagiário recebe **um** aviso `PLANO_ALTERADO` por gravação, e só se alguma coisa mudou.

**Pendência:** a preparação mostra `Falta o plano de atividades.` e o estágio **não começa** em três casos: não há atividades não canceladas; algum prazo está fora das datas; ou alguma atividade por submeter tem o prazo antes de hoje. Este último caso evita que um estágio que arranca atrasado comece com atividades logo "não entregues". Mudar as datas não altera os prazos: um prazo que fique fora volta a contar como pendência.

### Atividades do estágio (2026-11-16)

O `PUT /api/estagios/{id}/atividades` aceita em cada item `faseId`, `codigo` (null mantém), `competencias[]`, `orientacoes`, `dataInicioPrevista` (entre o início do estágio e o prazo), `responsavel`, `resultadoEsperado`, `criterioConclusao`, `evidencia`; `motivo` passa a ser a **justificação** (aceita também `justificacao`). Os campos novos a null ficam vazios. A resposta traz também `iniciadaEm`, `concluidaEm`, `tarefasFeitas` e `tarefasTotal`. Desde a V32 a atividade não tem `objetivo`; o `responsavel` fica (o supervisor define-o em «Ajustar»), mas já não vem do Plano Base.

- O **SUPERVISOR** pode usar esta rota, mas só para mudar `dataInicioPrevista`, `prazo`, `orientacoes` e `responsavel` de atividades existentes; criar, retirar ou mudar outro campo → 422 `O supervisor só ajusta datas, orientações e responsável.`. A ordem que envia é ignorada.
- Só se mexe em atividades ainda não entregues → 422 `Só é possível alterar atividades ainda não entregues.`

## Tarefas (passos) de uma atividade (2026-11-16)

| Verbo | Rota | Acesso | Faz |
|---|---|---|---|
| POST | `/api/atividades/{id}/tarefas` | EMPRESA, SUPERVISOR, ORIENTADOR (externo) | `{titulo (3–200), justificacao}` |
| PUT | `/api/atividades/{id}/tarefas/{tarefaId}` | idem | Muda o título |
| DELETE | `/api/atividades/{id}/tarefas/{tarefaId}?justificacao=` | idem | Apaga |
| PUT | `/api/atividades/{id}/tarefas/ordem` | idem | `{ids:[…], justificacao}` — todas, uma vez cada |
| POST | `/api/atividades/{id}/tarefas/{tarefaId}/marcar` | ESTUDANTE | `{feita: true|false}`; a primeira marcação passa a atividade a `EM_EXECUCAO` |
| POST | `/api/atividades/{id}/comecar` | ESTUDANTE | Pendente → Em execução sem tarefas; noutro estado 422 `Esta atividade já foi começada.` |

Todas devolvem o detalhe da atividade (com `tarefas[]`). Só em atividades ainda não entregues (422 `Esta atividade já foi entregue.` / `Esta atividade já não está aberta.`); o estudante só marca com o estágio em curso ou concluído (antes do início, 404 `Atividade não encontrada.`). Desmarcar todas não volta a Pendente. Uma atividade pode ser entregue com tarefas por marcar.

### Tarefas feitas em cada dia — para o diário (2026-12-11)

`GET /api/estagios/{id}/tarefas-feitas?de=AAAA-MM-DD&ate=AAAA-MM-DD` — quem lê o estágio. Devolve as tarefas marcadas como feitas entre `de` e `ate` (inclusive, dias de Luanda), por ordem de marcação:

```json
[{"data": "2026-12-10", "atividadeId": 41, "atividadeCodigo": "A02", "atividadeTitulo": "Estudo da arquitetura do produto",
  "tarefaId": 7, "titulo": "Dizer olá", "feitaEm": "2026-12-10T21:15:03Z"}]
```

O diário mostra-as em cada dia ("Tarefas feitas: A02 · Dizer olá"); o estagiário não escreve nada a mais. `ate` antes de `de` ou intervalo de 100 dias ou mais → 422. O estagiário recebe `[]` antes do início (o plano ainda é interno). Uma tarefa desmarcada deixa de aparecer.

## Entrega do estagiário

`POST /api/atividades/{id}/submeter` (ESTUDANTE, `multipart/form-data`):
- `descricao`: de 20 a 4000 caracteres.
- `anexos`: até 3 ficheiros, opcionais. Cada um é PDF, PNG ou JPEG, até 10 MB, e o tipo é decidido pelos primeiros bytes. O pedido inteiro pode ter até 31 MB.

Responde **200** com o detalhe:

```json
{ "atividade": { … },
  "estudante": { "id": 10, "nome": "Ana Silva" },
  "submissoes": [ { "numero": 1, "descricao": "…", "submetidaEm": "…",
                    "anexos": [ { "ficheiroId": 31, "nome": "prova.pdf", "tipo": "application/pdf", "tamanho": 20480 } ],
                    "decisao": "REJEITADA", "comentario": "…", "decididaPor": { "id": 20, "nome": "…" }, "decididaEm": "…" } ],
  "historico": [ { "evento": "CRIADA", "autor": { … }, "detalhe": null, "criadoEm": "…" } ] }
```

| Código | Mensagem |
|---|---|
| 400 | `A descrição deve ter entre 20 e 4000 caracteres.` · `No máximo 3 anexos.` |
| 422 | `O anexo deve ser PDF, PNG ou JPEG.` |
| 422 | `O estágio não está em curso.` (num estágio concluído, só se aceita se o prazo ainda não passou) |
| 422 | `Esta atividade não está à espera de entrega.` |
| 422 | `O prazo para submeter esta atividade terminou.` |
| 404 | `Atividade não encontrada.` (de outro estudante, ou o estágio ainda não começou) |

Não há rota para alterar uma entrega: `PUT /api/atividades/{id}` dá **405**.

| Verbo | Rota | Acesso |
|---|---|---|
| GET | `/api/atividades/{id}` | Quem vê o estágio (detalhe com as entregas e o histórico) |
| GET | `/api/atividades/anexos/{ficheiroId}` | Quem vê a atividade. O PDF abre no browser e as imagens descarregam-se. Caso contrário, 404 `Anexo não encontrado.` |

## Decisão do supervisor

| Verbo | Rota | Corpo |
|---|---|---|
| POST | `/api/atividades/{id}/validar` | `{ "comentario": "…" }`, opcional (até 1000) |
| POST | `/api/atividades/{id}/rejeitar` | `{ "comentario": "…5 a 1000…" }`. Sem ele: 400 `Indique o motivo da rejeição.` |
| POST | `/api/atividades/{id}/novo-prazo` | `{ "prazo": "2027-02-20", "motivo": "…5 a 1000…" }` |
| GET | `/api/atividades/por-validar` | — |

**Validar e rejeitar:**
- Só se aplicam a uma atividade `SUBMETIDA`; caso contrário dá 422 `Só é possível decidir atividades submetidas.`
- Continuam possíveis depois de o estágio terminar.
- Num estágio interrompido dão 422 `O estágio foi interrompido.`

**Novo prazo:**
- Só numa atividade `NAO_ENTREGUE` ou `REJEITADA`; caso contrário dá 422 `Só é possível dar novo prazo a atividades não entregues ou rejeitadas.`
- O prazo tem de ser hoje ou depois; caso contrário dá 422 `O prazo deve ser hoje ou depois.`
- A atividade volta a `POR_SUBMETER`. A entrega anterior fica, com a decisão que teve, e a seguinte é a n.º 2.

**Fila "Atividades por validar":**
- Mostra as atividades `SUBMETIDA` dos estágios em que quem pede é o supervisor atual. Para o orientador, só as dos externos.
- Vêm da mais antiga para a mais recente:

```json
[ { "atividadeId": 7, "estagioId": 3, "estudante": { "id": 10, "nome": "Ana Silva" }, "numeroEstudante": "INF2026A01",
    "titulo": "Ecrã de login", "descricaoPlano": "…", "prazo": "2027-02-13", "submetidaEm": "…", "anexos": 1 } ]
```

### Pedir correções e nova versão (2026-11-16)

`POST /api/atividades/{id}/pedir-correcoes` (SUPERVISOR; ORIENTADOR no externo), só numa `SUBMETIDA`:

```json
{ "observacoes": "Documente o PUT e o erro 404.", "prazo": "2027-02-20" }
```

- `observacoes` 5–1000 → 422 `Indique as observações da correção.`; `prazo` ≥ hoje (422 `O prazo da correção deve ser hoje ou depois.`); sem prazo fica o atual se ainda não passou (senão 422 `Indique o prazo da correção.`).
- A entrega fica com `decisao: "CORRECAO"` e as observações; a atividade passa a `EM_CORRECAO`; aviso `ATIVIDADE_CORRECAO` ★ ao estagiário.
- O estagiário envia **nova versão** pelo mesmo `POST /submeter` (submissão `numero` + 1); a anterior nunca muda. Fora de Pendente/Em execução/Em correção → 422 `Esta atividade não está à espera de entrega.`
- **Validar** preenche `concluidaEm`. **Novo prazo** volta a `EM_EXECUCAO` se o trabalho já tinha começado, senão a `POR_SUBMETER`.

## Prazos automáticos

A tarefa de hora a hora (`app.estagios.transicoes-cron`), depois das transições do estágio, faz duas coisas:
- **Não entregue:** as atividades ainda não entregues (`POR_SUBMETER`, `EM_EXECUCAO`, `EM_CORRECAO`) com o prazo já passado, em estágios em curso ou concluídos, passam a `NAO_ENTREGUE` e geram o aviso `ATIVIDADE_NAO_ENTREGUE`.
- **Lembrete:** as atividades ainda não entregues de estágios em curso cujo prazo termina nos próximos 2 dias geram o aviso `ATIVIDADE_PRAZO`, uma só vez. Um novo prazo volta a permitir o lembrete.

Nas duas, correr outra vez no mesmo dia não repete nada. Cada atividade é tratada na sua transação: um conflito (por exemplo, a empresa a editar a mesma atividade) fica no log e essa atividade fica para a hora seguinte, sem desfazer as outras nem travar as transições do estágio.

## No resumo e na avaliação

- `GET /api/estagios/{id}/resumo` traz `atividades`:
  - `total`: as atividades não canceladas;
  - `validadas`, `rejeitadas`, `naoEntregues`, `porSubmeter`, `submetidas`, `emExecucao` e `emCorrecao`;
  - `progressoTarefas`: `{feitas, total}` somados em todas as atividades não canceladas;
  - `percentagemCumprida`: validadas ÷ (atividades com prazo já passado ou já decididas); vem `null` sem base. Uma atividade em correção com prazo ainda aberto não conta; uma em execução com prazo passado conta.
- A ficha da empresa (`/avaliacao/ficha`) traz os mesmos números em `atividades`, como **prova**. Não entram na nota.
- O painel de acompanhamento traz `atividadesPorValidar` (submetidas por verificar; para o orientador só nos externos) e marca `motivoRisco: "ATIVIDADES"` quando há 2 ou mais atividades não entregues ou rejeitadas. Esta verificação só se faz depois das horas e da assiduidade.

## Teste de ponta a ponta

`bash scripts/e2e-plano.sh` percorre:
1. O modelo e a pendência.
2. Aplicar o modelo e o início do estágio.
3. A entrega com anexo e a entrega fechada.
4. Rejeitar, novo prazo e a segunda entrega validada.
5. O prazo falhado.
6. A alteração do plano depois do início e as rotas das tarefas, que já não existem.
