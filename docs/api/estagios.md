# Estágio e acompanhamento — `/api/estagios` (Fases 4 e 5A)

[← Guia da API](README.md)

O estágio nasce **automaticamente** quando o estudante confirma uma oferta (`POST /api/candidaturas/{id}/confirmar`).

| Quem | O que faz |
|---|---|
| Empresa | Prepara o estágio e define o plano de atividades ([atividades.md](atividades.md)) |
| Coordenação | Atribui o orientador |
| Estudante | Regista o dia a dia e entrega as atividades do plano |
| Supervisor | Valida os registos e as atividades entregues |
| Orientador | Deixa observações |

O estágio começa e termina sozinho.

## Estados

| Estado | Como se chega |
|---|---|
| `EM_PREPARACAO` | Criado com a confirmação (ou com a aprovação de um estágio externo) |
| `EM_CURSO` | Automático, quando chega a data de início **e** não há pendências |
| `CONCLUIDO` | Automático, no dia seguinte à data de fim |
| `INTERROMPIDO` | Pela coordenação, com motivo (por iniciativa própria ou ao aceitar um pedido) |

A **tarefa automática** corre de hora a hora (`app.estagios.transicoes-cron`). O início pode, por isso, acontecer até uma hora depois de tudo ficar pronto. Se a data de fim já tiver passado, o estágio **não** arranca: fica atrasado até a empresa preparar de novo ou a coordenação o interromper.

**Pendências** (lista `pendencias` no detalhe, só em preparação):
- `Falta o supervisor.`
- `Falta o orientador.`
- `Faltam as datas de início e fim.`
- `Falta o horário e os dias de trabalho.`
- `Falta o local do estágio.` (não aparece nos estágios `REMOTO`)
- `Falta o plano de atividades.` (sem atividades, ou com algum prazo fora das datas; ver [atividades.md](atividades.md))
- `Documentos por validar: …`

**Atrasado** (`atrasado: true`): ainda em preparação, a data de início já passou e há pendências.

## Quem vê o quê

| Perfil | Estágios que vê | Pode fazer |
|---|---|---|
| ESTUDANTE | O seu | "Marcar presença"/"Marcar saída", registos, entregar atividades, pedir interrupção |
| EMPRESA | Os da sua empresa | Preparação, plano de atividades, horário, trocar supervisor, data de fim, pedir interrupção |
| SUPERVISOR | Aqueles em que é o supervisor **atual** | Validar, devolver e marcar falta, dias especiais, validar ou rejeitar atividades, horário |
| ORIENTADOR | Aqueles em que é o orientador atual | Observações; num **estágio externo**, também o que o supervisor faria, o horário e a data de fim (ver [estagios-externos.md](estagios-externos.md)) |
| INSTITUICAO | Os dos estudantes da sua instituição | Orientador, interromper, responder a pedidos |
| ADMIN | Todos | Só leitura |

Um estágio (ou registo, atividade, observação…) fora do alcance de quem pede dá **404**.

## Rotas

| Verbo | Rota | Acesso |
|---|---|---|
| GET | `/api/estagios?estado=&atrasado=&semOrientador=&interrupcaoPedida=&termo=&cursoId=&orientadorId=&tipo=&semInterrompidos=&de=&ate=&empresaId=&aDecorrer=&avaliacao=&ultimo=&anoLetivoId=&page=&size=` | Todos (cada um vê os seus; os filtros a partir de `semOrientador` só para a coordenação e o ADMIN) |
| GET | `/api/estagios/meu` | ESTUDANTE |
| GET | `/api/estagios/acompanhamento?todos=` | ORIENTADOR, SUPERVISOR, EMPRESA (os seus estágios, com o progresso; ver abaixo) |
| GET | `/api/estagios/{id}` · `/{id}/historico` · `/{id}/resumo` | Todos |
| PUT | `/api/estagios/{id}/preparacao` | EMPRESA |
| PATCH | `/api/estagios/{id}/supervisor` · `/{id}/data-fim` | EMPRESA (em curso); a data de fim de um externo muda-a o ORIENTADOR |
| PATCH | `/api/estagios/{id}/horario` | EMPRESA, SUPERVISOR (em curso); ORIENTADOR no externo |
| PATCH | `/api/estagios/{id}/confirmar-horario` · `/{id}/acompanhamento` | ORIENTADOR de um estágio externo |
| GET | `/api/estagios/{id}/presenca/hoje` | ESTUDANTE |
| POST | `/api/estagios/{id}/presenca/entrada` · `/presenca/saida` | ESTUDANTE |
| PUT | `/api/registos/{id}/saida` | ESTUDANTE (saída esquecida) |
| POST | `/api/registos/{id}/falta` | SUPERVISOR |
| PATCH | `/api/estagios/{id}/orientador` | INSTITUICAO |
| PATCH | `/api/estagios/orientador-lote` | INSTITUICAO (o mesmo orientador para vários; tudo ou nada) |
| POST | `/api/estagios/{id}/interromper` | INSTITUICAO |
| POST · GET | `/api/estagios/{id}/pedidos-interrupcao` | ESTUDANTE, EMPRESA · todos |
| GET | `/api/pedidos-interrupcao?estado=` | INSTITUICAO (fila da instituição) |
| POST | `/api/pedidos-interrupcao/{id}/aceitar` · `/recusar` | INSTITUICAO |
| POST · GET | `/api/estagios/{id}/registos` | ESTUDANTE · todos (`?de=&ate=&estado=`) |
| PUT | `/api/registos/{id}` | ESTUDANTE |
| POST | `/api/registos/{id}/validar` · `/devolver` | SUPERVISOR |
| POST | `/api/estagios/{id}/registos/validar-lote` | SUPERVISOR |
| GET | `/api/registos/por-validar` | SUPERVISOR, ORIENTADOR (só externos) |
| POST | `/api/registos/validar-lote` | SUPERVISOR, ORIENTADOR (só externos) |
| GET · POST | `/api/estagios/{id}/dias-especiais` | Todos · SUPERVISOR |
| DELETE | `/api/dias-especiais/{id}` | SUPERVISOR |
| POST | `/api/dias-especiais/lote` | SUPERVISOR, ORIENTADOR (só externos) |
| GET · PUT | `/api/estagios/{id}/atividades` | Plano de atividades — ver [atividades.md](atividades.md) (as rotas `/api/tarefas/**` saíram em 2026-11-15) |
| GET · POST | `/api/estagios/{id}/observacoes` | Todos (`?registoId=`) · ORIENTADOR |
| PUT · DELETE | `/api/observacoes/{id}` | O autor, nas primeiras 24 h |

---

## Lista — `GET /api/estagios`

Página de estágios, cada um no formato do detalhe. O âmbito vem do papel de quem pede (o estudante vê o seu, a empresa os da empresa, a coordenação os da instituição, etc.).

| Parâmetro | Quem | Efeito |
|---|---|---|
| `estado`, `atrasado` | Todos | Por estado; `atrasado=true`: em preparação com a data de início já passada |
| `semOrientador=true` | Coordenação, ADMIN | Em preparação ou em curso sem orientador |
| `interrupcaoPedida=true` | Coordenação, ADMIN | Com um pedido de interrupção aberto |
| `termo` | Coordenação, ADMIN | Nome ou número do estudante (contém, sem distinguir maiúsculas) |
| `cursoId`, `orientadorId` | Coordenação, ADMIN | Do curso; acompanhados por esse orientador |
| `tipo` | Coordenação, ADMIN | `EMPRESA` (numa empresa parceira), `INTERNO` ou `EXTERNO` |
| `semInterrompidos=true` | Coordenação, ADMIN | Tira os `INTERROMPIDO` |
| `de`, `ate` | Coordenação, ADMIN | Dias (`2026-09-15`), os dois incluídos, no fuso de Luanda: só os **criados** nesse período. Com `semInterrompidos`, é o que o número «Estágios» do painel conta |
| `empresaId` | Coordenação, ADMIN | Só os estágios nesta empresa (a tabela «Empresas» do painel) |
| `aDecorrer=true` | Coordenação, ADMIN | Só `EM_PREPARACAO` e `EM_CURSO` (os estagiários de cada orientador no painel) |
| `avaliacao=fechada\|pendente` | Coordenação, ADMIN | Com a avaliação `FECHADA` / sem ela (outro valor não filtra): «Avaliados» e «Concluídos, à espera da nota» do percurso |
| `ultimo=true` | Coordenação, ADMIN | Só o estágio que conta no percurso: não interrompido, de estudantes com a conta ativa e curso, criado entre `de` e `ate` ou, mesmo criado antes, ainda em preparação ou em curso |
| `anoLetivoId=` | Coordenação, ADMIN | Os estágios do ano letivo da instituição: criados entre o início e o fim do ano (Luanda) e, no ano ativo, também os ainda em preparação ou em curso criados antes. Com `de`/`ate` explícitos o ano é ignorado. Sem ele, todos os anos |

Nos outros papéis os filtros da coordenação são ignorados: não alargam o que cada um pode ver.

## Estágio

### `GET /api/estagios/{id}` — Detalhe

```json
{
  "id": 3, "estado": "EM_PREPARACAO",
  "estudante": { "id": 10, "nome": "Ana Silva" }, "numeroEstudante": "INF2026A01", "cursoNome": "Engenharia Informática",
  "vaga": { "id": 5, "nome": "Backend Java" }, "empresa": { "id": 2, "nome": "Tech Angola" },
  "supervisor": { "id": 12, "nome": "Carlos Supervisor" }, "orientador": null,
  "dataInicio": "2026-11-02", "dataFim": "2027-01-29", "inicioEfetivo": null,
  "horasSemanais": 40.0, "diasTrabalho": ["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY"],
  "horaEntrada": "08:00:00", "horaSaida": "17:00:00", "pausaMinutos": 60,
  "modalidade": "PRESENCIAL", "diasPresenciais": [],
  "local": { "latitude": -8.8147, "longitude": 13.2302, "raioMetros": 300 },
  "atrasado": false, "pendencias": ["Falta o orientador."],
  "pedidoInterrupcaoAberto": false, "motivoInterrupcao": null
}
```

`inicioEfetivo` é o dia em que passou a `EM_CURSO`. Os dias anteriores nunca contam como faltas.

`local` só aparece à empresa, ao supervisor, à coordenação e ao ADMIN; para o estudante e o orientador vem `null`. `horasSemanais` é calculado a partir do horário.

### `PUT /api/estagios/{id}/preparacao` — Preparar (empresa)

Só em `EM_PREPARACAO`; pode repetir-se.

```json
{ "supervisorId": 12, "dataInicio": "2026-11-02", "dataFim": "2027-01-29",
  "diasTrabalho": ["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY"],
  "horaEntrada": "08:00", "horaSaida": "17:00", "pausaMinutos": 60,
  "modalidade": "HIBRIDO", "diasPresenciais": ["MONDAY","WEDNESDAY"],
  "local": { "latitude": -8.8147, "longitude": 13.2302, "raioMetros": 300 } }
```

| Campo | Regras |
|---|---|
| `horaEntrada`, `horaSaida` | `HH:mm`; a saída tem de ser depois da entrada |
| `pausaMinutos` | 0 a 180; por omissão 60 |
| `modalidade` | `PRESENCIAL`, `HIBRIDO` ou `REMOTO` |
| `diasPresenciais` | Só em `HIBRIDO`: dias de trabalho em que a localização é verificada |
| `local` | Obrigatório se não for `REMOTO`. O frontend escolhe o ponto num mapa. `raioMetros` de 100 a 2000 (por omissão 300) |

**Horas** (Fase 5A):
- **Horas semanais:** horas diárias × dias de trabalho, entre 4 e 60. As horas diárias são saída − entrada, menos a pausa **só se passar de 6 h**, que é a mesma regra do dia marcado. Por exemplo, 09:00–13:00 dá 4 h.
- **Horas previstas do estágio** (horas diárias × dias de trabalho do período): têm de ser **pelo menos 80**, como manda o regulamento do INSUTEC.

| Código | Mensagem |
|---|---|
| 400 | Campo em falta; `Indique pelo menos um dia de trabalho.`; `A pausa deve estar entre 0 e 180 minutos.`; raio ou coordenadas fora dos limites |
| 422 | `A hora de saída tem de ser depois da hora de entrada.` |
| 422 | `O horário dá 2,5 horas semanais; deve estar entre 4 e 60.` |
| 422 | `O estágio prevê 40 horas; o mínimo é 80.` |
| 422 | `O local do estágio é obrigatório para estágios presenciais ou híbridos.` |
| 422 | `Indique os dias presenciais do estágio híbrido.` / `Os dias presenciais têm de ser dias de trabalho.` |
| 422 | `Só é possível preparar um estágio em preparação.` |
| 422 | `O supervisor tem de ser um supervisor ativo da sua empresa.` |
| 422 | `A data de fim tem de ser depois da data de início.` |
| 422 | `O estágio não pode durar mais de 12 meses.` |
| 422 | `A data de início não pode ser anterior à confirmação da candidatura.` |
| 422 | `Os dias de trabalho não podem repetir-se.` |

### Alterações

| Rota | Corpo | Regras |
|---|---|---|
| `PATCH /{id}/supervisor` (empresa) | `{ "supervisorId": 13 }` | Só em curso; o supervisor anterior deixa de ver o estágio |
| `PATCH /{id}/data-fim` (empresa) | `{ "dataFim": "2027-02-28" }` | Só em curso; não antes de hoje (`A data de fim não pode ser anterior a hoje.`) |
| `PATCH /{id}/orientador` (coordenação) | `{ "orientadorId": 5 }` | Em preparação ou em curso; orientador ativo da instituição do estudante |
| `PATCH /{id}/horario` (empresa ou supervisor) | `{ "horaEntrada": "07:30", "horaSaida": "16:30", "pausaMinutos": 60 }` | Só em curso; vale para os dias seguintes (o dia em curso fica com o horário que tinha na entrada). Histórico: `"08:00–17:00 → 07:30–16:30"` |

Fora do estado certo a resposta é 422 `Esta alteração não é possível no estado atual do estágio.` Cada alteração fica no histórico (`GET /{id}/historico`), com evento, origem, autor e detalhe (por exemplo `"Ana → Carlos"`).

### Orientador para vários — `PATCH /api/estagios/orientador-lote` (coordenação)

`{ "estagioIds": [3, 4, 7], "orientadorId": 5 }` — de 1 a 50 estágios, processados por ordem crescente, com as regras da atribuição individual. **Tudo ou nada:** se algum falhar, nada muda e o 422 traz uma linha por estudante (`"Ana Silva: …"`; fora do alcance, `"Estágio 7: Estágio não encontrado."`). Responde 200 com os estágios atualizados.

### Interrupção

- **`POST /{id}/interromper`** (coordenação), com `{ "motivo": "…10 a 1000 caracteres…" }`.
  - O estágio passa a `INTERROMPIDO`.
  - Se houver um pedido aberto, fica aceite.
- **`POST /{id}/pedidos-interrupcao`** (estudante ou empresa), com o mesmo corpo. Responde **201**.
  - Só um pedido aberto de cada vez; um segundo dá 409 `Já existe um pedido de interrupção aberto para este estágio.`
- **`POST /api/pedidos-interrupcao/{id}/aceitar`**: corpo opcional `{ "resposta": "…" }`. O estágio é interrompido com o motivo do pedido.
- **`POST /api/pedidos-interrupcao/{id}/recusar`**: `{ "resposta": "…5 a 1000…" }` obrigatória.
- **Erros comuns:**
  - 422 `O estágio já terminou.`
  - 422 `Este pedido já foi respondido.`
  - 404 `Pedido não encontrado.`

- **`GET /api/pedidos-interrupcao?estado=ABERTO`** (coordenação): a fila dos pedidos dos estudantes da instituição, do mais antigo para o mais recente (sem `estado`, todos). Cada item: `id`, `estagioId`, `estudante {id, nome}`, `numeroEstudante`, `empresa {id, nome}`, `origem` (`ESTUDANTE`/`EMPRESA`), `pedidoPor {id, nome}`, `motivo`, `criadoEm`.

**Depois de uma interrupção o estudante pode voltar a candidatar-se** a outras vagas. A candidatura de origem continua `CONFIRMADA` e o lugar na vaga continua ocupado.

---

## Estágio interno (2026-11-23)

Um estágio no próprio INSUTEC, criado pela **coordenação**, com o **plano do curso** do estudante ([cursos.md](cursos.md#plano-do-curso--get--put-apicursosidplano-2026-11-23)). O professor é o **orientador** e faz o papel do supervisor (como no externo): valida o diário e as entregas, marca dias especiais, ajusta o plano, muda o horário (também em preparação) e a data de fim, e preenche a ficha diretamente (sem PDF). Não tem sessões de acompanhamento (`PATCH …/acompanhamento` dá 404) nem confirmação do horário.

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| POST | `/api/estagios/internos/previsao` | INSTITUICAO | Data de fim proposta: `{ "estudanteId", "dataInicio", "diasTrabalho", "horaEntrada", "horaSaida", "pausaMinutos" }` → `{ "dataFimProposta", "horasPlano" }` |
| POST | `/api/estagios/internos` | INSTITUICAO | Criar: `{ "estudanteId", "orientadorId", "setor", "horario": { …o mesmo da preparação, com dataInicio e dataFim… } }` → `201` com o estágio |

- **Entidade:** o estágio liga-se à empresa da própria instituição (estado de aprovação `INTERNA`, nome = sigla da instituição, sem conta), que não aparece em nenhuma lista de empresas. O detalhe traz `interno: true`, `setor` e `fimDoPlano` (o último prazo calculado com o horário atual).
- **Prazos pelas horas:** cada módulo vira uma fase com `horas`; o prazo das suas atividades é o dia de trabalho em que as horas acumuladas chegam ao fim do módulo (sem fins de semana nem feriados marcados). A data de fim proposta é o mais tarde de «plano terminado» e «80 h».
- **Recálculo** (atividades com `prazoCalculado`, por entregar): ao mudar o horário, ao marcar ou tirar um `FERIADO_DISPENSA` e no arranque (a partir do início efetivo). Em curso, o passado não se reescreve: cada mudança de horário guarda uma âncora (o dia e as horas previstas até lá) e os recálculos seguintes partem dela; os prazos já passados ficam. Criar o interno também rejeita um pedido de estágio externo pendente do estudante. Um prazo mudado à mão (novo prazo, correção com prazo novo, edição do plano) deixa de ser recalculado. Fica no histórico do plano como `PRAZOS_RECALCULADOS`.
- **Erros:** `O estudante já tem um estágio.` · `O curso deste estudante ainda não tem plano do curso.` · `O orientador tem de ser um orientador ativo da instituição do estudante.` · `Com este horário, as N h do plano só terminam a DD/MM.` · as do horário (80 h, local no presencial, …).
- **Avisos:** o estudante recebe `ESTAGIO_INTERNO` (★) e o professor `ORIENTADOR_ATRIBUIDO`.

## Presença: "Marcar presença" e "Marcar saída" (Fase 5A)

O estudante **não escreve as horas**. Carrega em dois botões, e a hora vem sempre do servidor.

| Passo | Rota | O que acontece |
|---|---|---|
| Estado do dia | `GET /{id}/presenca/hoje` | `{ data, diaDeTrabalho, diaEspecial, registo }`. `registo` é null se ainda não entrou |
| **Marcar presença** | `POST /{id}/presenca/entrada` com `{ "latitude": -8.81, "longitude": 13.23, "precisaoMetros": 10 }` (tudo opcional) | Cria o registo do dia em **`ABERTO`**, com a hora de entrada e o horário em vigor copiado. Responde **201** |
| **Marcar saída** | `POST /{id}/presenca/saida` com `{ "atividades": "…", "latitude": …, "longitude": …, "precisaoMetros": … }` | Fecha o registo: horas = saída − entrada (menos a pausa se passar de 6 h), arredondadas à meia hora **para baixo**, no máximo 12. Fica **`SUBMETIDO`** |
| **Saída esquecida** | `PUT /api/registos/{id}/saida` com `{ "horaSaida": "17:00", "atividades": "…" }` | Só para um registo `ABERTO`, dentro do prazo de 3 dias. Fica com o aviso `SAIDA_MANUAL` |
| **Não marcou nada** | `POST /{id}/registos` (registo tardio, abaixo) | Só para dias passados. Fica com o aviso `SEM_MARCACAO` |

**Localização** (só no momento dos botões; não há seguimento):
- **O que fica guardado:** as coordenadas e a distância ao local, **só nos dias presenciais**. Num dia remoto (ou num dia não presencial de um estágio híbrido), as coordenadas enviadas são descartadas.
- **Quem as vê:** **só** o supervisor do estágio, a coordenação e o ADMIN. O estudante, a empresa e o orientador veem só os avisos (`entrada`/`saida` vêm `null`).

**Avisos** (`avisos`) — **não bloqueiam nada**; quem decide é o supervisor:

| Aviso | Quando |
|---|---|
| `ATRASO` | "Marcar presença" depois da hora de entrada + 15 min (`app.estagios.tolerancia-minutos`), num dia de trabalho |
| `SAIDA_ANTECIPADA` | "Marcar saída" antes da hora de saída − 15 min |
| `FORA_DO_LOCAL` | Entrada ou saída a mais do que o raio + a precisão do GPS (no máximo 100 m de margem), num dia presencial |
| `SEM_LOCALIZACAO` | O estudante não autorizou a localização, num dia presencial |
| `SAIDA_MANUAL` | Hora de saída escrita à mão |
| `SEM_MARCACAO` | Registo tardio |

**Dias presenciais:**
- **Quais são:** todos os dias de trabalho em `PRESENCIAL`; os `diasPresenciais` em `HIBRIDO`; nenhum em `REMOTO`.
- **Estágios da Fase 4 sem modalidade:** não são verificados.

**Erros:**
- 422 `O estágio não está em curso.`
- 422 `Hoje não está dentro do período do estágio.`
- 422 `Hoje está marcado como dia especial.`
- 409 `Já marcou a entrada hoje.`
- 422 `Ainda não marcou a entrada hoje.` (também numa "Marcar saída" depois da meia-noite: o dia anterior fica `ABERTO` e completa-se com a saída manual)
- 422 `Esteve menos de meia hora; não é possível fechar o dia.`
- 422 `Só é possível registar a saída de um dia em aberto.`
- 422 `A hora de saída tem de ser depois da entrada.`
- 422 `A hora de saída não pode ser no futuro.` (saída esquecida)

**As horas de um dia marcado não se mudam à mão:** um `PUT /api/registos/{id}` num registo com "Marcar presença" muda só as atividades; o campo `horas` é ignorado.

**Limitação:** a localização do telemóvel pode ser falsificada por quem souber. A garantia final é o supervisor, que está no local.

---

## Registo diário

### `POST /api/estagios/{id}/registos` — Registo tardio (estudante)

Desde a Fase 5A, serve só para **dias passados sem marcação**: para hoje dá 422 `Para hoje use a marcação de entrada e saída.` Fica com o aviso `SEM_MARCACAO`.

```json
{ "data": "2026-11-10", "atividades": "Implementei o ecrã de login.", "horas": 7.5 }
```

- `atividades`: de 10 a 2000 caracteres.
- `horas`: de 0,5 a 12, em meias horas.
- O registo diário já não liga tarefas: um `tarefaIds` antigo no pedido é ignorado.
- Responde **201** com o registo:

```json
{ "id": 21, "data": "2026-11-10", "atividades": "…", "horas": 7.5, "estado": "SUBMETIDO",
  "noPrazo": true, "diaDeTrabalho": true, "comentarioDevolucao": null,
  "submetidoEm": "…", "devolvidoEm": null, "validadoEm": null, "prazoCorrecao": null }
```

| Código | Mensagem | Quando |
|---|---|---|
| 422 | `O estágio não está em curso.` | Em preparação ou interrompido. **Concluído aceita** os últimos dias, dentro do prazo |
| 422 | `A data está fora do período do estágio.` | Antes do início efetivo ou depois do fim |
| 422 | `Não é possível registar dias futuros.` | |
| 422 | `O prazo para registar este dia terminou.` | Mais de **3 dias** depois da data (hora de Luanda): o dia 10 regista-se até ao fim do dia 13 |
| 422 | `Este dia está marcado como dia especial.` | Feriado ou falta justificada |
| 409 | `Já existe um registo para este dia.` | Um registo por data |
| 422 | `As horas devem ser em meias horas.` | Ex.: 7,3 |

Um dia fora dos dias de trabalho (por exemplo, um sábado) é aceite e conta como horas extra (`diaDeTrabalho: false`).

### `PUT /api/registos/{id}` — Corrigir (estudante)

- **Quando se pode:** enquanto `SUBMETIDO`, ou `DEVOLVIDO` dentro de **3 dias** a contar da devolução (o fim vem em `prazoCorrecao`). Um devolvido corrigido volta a `SUBMETIDO`.
- **A data não muda.**
- **Erros:**
  - 422 `Um registo validado não pode ser alterado.`
  - 422 `O prazo para corrigir este registo terminou.`

### Decisão do supervisor

- **Validar:** `POST /api/registos/{id}/validar`.
- **Devolver:** `POST /api/registos/{id}/devolver`, com `{ "comentario": "…5 a 1000…" }`.
  - Os dois só se aplicam a registos `SUBMETIDO`; caso contrário dá 422 `Só é possível decidir registos submetidos.`
  - Continuam possíveis depois de o estágio terminar.
- **Validar em lote:** `POST /api/estagios/{id}/registos/validar-lote`, com `{ "ids": [21, 22] }` (até 100).
  - É **tudo ou nada**: se algum id não for um registo submetido deste estágio, nenhum é validado.
  - O erro é 422 `Alguns registos não podem ser validados: 22, 99.`
- **Marcar falta** (Fase 5A): `POST /api/registos/{id}/falta`, com `{ "motivo": "…5 a 1000…" }`.
  - Num registo `ABERTO` ou `SUBMETIDO`, passa a **`FALTA`**: é definitivo, o estudante já não o altera, e o dia conta como falta **logo**, no resumo, sem esperar pelo prazo de 3 dias. As horas desse registo deixam de contar.
  - Serve para quando o estudante registou um dia em que não esteve; antes, o supervisor só o podia devolver.
  - **Erros:** num `VALIDADO` dá 422 `Um registo validado não pode ser marcado como falta.`; noutros estados, 422 `Só é possível marcar falta em registos em aberto ou submetidos.`
- **Editar com `PUT /api/registos/{id}`** (estudante): um registo `ABERTO` dá 422 `Feche o dia com a saída.`; um `FALTA` dá 422 `Um registo marcado como falta não pode ser alterado.`

---

## Fila "Por validar" (supervisor e orientador)

### `GET /api/registos/por-validar`

Os registos **submetidos** de todos os estagiários: para o supervisor, dos estágios em que é o supervisor atual; para o orientador, só dos seus estágios **externos**. Por data (o mais antigo primeiro) e depois pelo nome do estudante. Uma só consulta.

```json
[ { "registoId": 51, "estagioId": 3, "estudante": { "id": 10, "nome": "Ana Silva" }, "numeroEstudante": "INF2026A01",
    "data": "2027-02-01", "entradaEm": "2027-02-01T07:02:00Z", "saidaEm": "2027-02-01T16:05:00Z", "pausaMinutos": 60,
    "horas": 8.0, "avisos": ["ATRASO"], "atividades": "Testes do módulo de autenticação.",
    "submetidoEm": "2027-02-01T17:10:00Z" } ]
```

### `POST /api/registos/validar-lote`

`{ "registoIds": [51, 52, 60] }` — de 1 a 100 registos, de estágios diferentes. **Tudo ou nada:** se algum não existir, não estiver submetido ou não for de um estágio que acompanha, nenhum é validado.

| Código | Mensagem |
|---|---|
| 400 | `Indique os registos a validar.` · `No máximo 100 registos de cada vez.` |
| 422 | `Alguns registos não podem ser validados: 52, 60.` |

As **atividades** submetidas têm a sua própria fila, `GET /api/atividades/por-validar` (ver [atividades.md](atividades.md)).

## Ações para vários estágios — `POST /api/dias-especiais/lote`

O mesmo dia especial em vários estágios de uma vez (de 1 a 50). As tarefas em lote saíram com o plano de atividades. O supervisor usa os seus estágios; o orientador, só os externos. Cada estágio segue as mesmas regras da criação individual.

```json
{ "estagioIds": [3, 4, 7], "data": "2027-02-15", "tipo": "FERIADO_DISPENSA", "nota": "Feriado municipal" }
```

- **201:** a lista do que foi criado (um dia em cada estágio).
- **Tudo ou nada:** tenta todos; se algum falhar, nada é criado e o 422 traz uma linha por estudante, `"<nome>: <motivo>"` (por exemplo `Bruno Costa: A data está fora do período do estágio.`). Um estágio fora do alcance aparece como `Estágio <id>: Estágio não encontrado.`, sem revelar de quem é.
- **400:** `Escolha pelo menos um estagiário.` · `No máximo 50 estágios de cada vez.` e as validações dos campos.

## Dias especiais (supervisor)

`POST /api/estagios/{id}/dias-especiais`, com `{ "data": "2026-12-25", "tipo": "FERIADO_DISPENSA", "nota": "Natal" }`.

- **Tipos:**
  - `FERIADO_DISPENSA`: o dia não é esperado.
  - `FALTA_JUSTIFICADA`: não penaliza.
- **Datas:** dentro do período do estágio; podem ser futuras.

**Erros:**
- 409 `Este dia já está marcado.`
- 422 `Este dia já tem um registo.` (o supervisor decide primeiro o registo)
- 422 `A data está fora do período do estágio.`
- 422 `O estágio já terminou.` (também ao apagar)

---

## Plano de atividades (substitui as tarefas)

Desde 2026-11-15 o supervisor já não cria tarefas: a empresa define o plano, o estudante entrega cada atividade até ao prazo (a entrega fica fechada) e o supervisor valida ou rejeita. Tudo em [atividades.md](atividades.md).

---

## Observações (orientador)

`POST /api/estagios/{id}/observacoes`, com `{ "texto": "…3 a 2000…", "registoId": 21 }` (o `registoId` é opcional). É possível em qualquer estado, incluindo depois de o estágio terminar.

O autor pode editar ou apagar durante **24 horas** (`podeAlterarAte`). Depois disso dá 422 `Só pode alterar as suas observações nas primeiras 24 horas.`

---

## Acompanhamento do orientador, do supervisor e da empresa — `GET /api/estagios/acompanhamento`

ORIENTADOR, SUPERVISOR e EMPRESA (os outros recebem 403). Os estágios em que é o orientador atual — para o supervisor, o supervisor atual; para a empresa, os estágios da empresa sem os externos — com o progresso e o que está pendente (o painel), numa só resposta.

- **Por omissão:** em preparação, em curso e concluídos com a avaliação por fechar. Para o supervisor, os concluídos saem também quando a ficha da empresa já foi submetida (a parte dele acabou).
- **Para a empresa, por omissão:** só em preparação e em curso.
- **Com `?todos=true`:** todos; para o orientador e o supervisor, também os interrompidos, os de avaliação fechada e os de ficha submetida.

```json
[ { "estagioId": 3, "estudante": { "id": 10, "nome": "Ana Silva" }, "numeroEstudante": "INF2026A01", "cursoNome": "Eng. Informática",
    "empresa": { "id": 2, "nome": "Tech Angola" }, "externo": false, "estado": "EM_CURSO", "dataInicio": "2027-01-04", "dataFim": "2027-04-30",
    "horasValidadas": 40.0, "horasPrevistas": 664.3, "horasEsperadas": 177.1, "assiduidade": 100.0,
    "registosPorValidar": 0, "horarioPorConfirmar": false, "relatorioEntregue": false, "avaliacaoEstado": null,
    "emRisco": true, "motivoRisco": "HORAS", "fichaSubmetida": null, "prazoFicha": "2027-05-07",
    "supervisor": { "id": 20, "nome": "Carlos Neto" }, "pendencias": [], "interrupcaoPedidaEm": null } ]
```

| Campo | Cálculo |
|---|---|
| `horasPrevistas` | Horas semanais × dias do período (início efetivo, ou início, até ao fim) ÷ 7 |
| `horasEsperadas` | As horas previstas até hoje (o `horasPrevistas` do resumo) |
| `registosPorValidar` | Registos submetidos. Para o supervisor e a empresa, em todos os seus estágios; para o orientador, só nos externos (nos outros valida o supervisor e vem 0) |
| `horarioPorConfirmar` | Estágio externo em preparação sem `horarioConfirmadoEm` |
| `relatorioEntregue`, `avaliacaoEstado` | Relatório final entregue e o estado da avaliação (null se ainda não há) |
| `fichaSubmetida` | A ficha da empresa já foi submetida; `false` se não; `null` se ainda não há avaliação |
| `prazoFicha` | Prazo da ficha da empresa (data de fim + `app.avaliacao.prazo-ficha-dias`); `null` sem data de fim |
| `supervisor` | O supervisor atual (`id`, `nome`); `null` sem supervisor |
| `pendencias` | Só em preparação: o que falta à empresa preparar ("Falta o supervisor.", "Faltam as datas de início e fim.", "Falta o horário e os dias de trabalho.", "Falta o local do estágio."); vazia nos outros estados |
| `interrupcaoPedidaEm` | Quando foi feito o pedido de interrupção ainda aberto; `null` sem pedido |
| `emRisco`, `motivoRisco` | Só em curso: `HORAS` se as horas validadas ficam abaixo de 80% das esperadas; senão `ASSIDUIDADE` se a assiduidade fica abaixo de 85%; senão `ATIVIDADES` se há 2 ou mais atividades do plano não entregues ou rejeitadas |

Os dados de todos os estágios vêm com uma consulta por tabela (estágios com o estudante, a empresa e o supervisor, registos, pedidos de interrupção abertos, dias especiais, atividades do plano, avaliações, relatórios, fichas).

## Resumo — `GET /api/estagios/{id}/resumo`

É calculado no momento e alimenta a nota base da Fase 5.

```json
{
  "diasPrevistos": 14, "diasComRegisto": 12, "faltasJustificadas": 1, "diasEmFalta": 1,
  "assiduidade": 92.3, "pontualidade": 100.0,
  "horasValidadas": 88.0, "horasSubmetidas": 96.0, "horasPrevistas": 85.7, "horasExtra": 4.0,
  "registos": { "submetidos": 1, "validados": 11, "devolvidos": 0, "devolvidosNaoCorrigidos": 0 },
  "atividades": { "total": 8, "validadas": 3, "rejeitadas": 1, "naoEntregues": 1, "porSubmeter": 2, "submetidas": 1, "percentagemCumprida": 60.0 },
  "observacoes": 4
}
```

| Indicador | Cálculo |
|---|---|
| `diasPrevistos` | Dias de trabalho de `inicioEfetivo` até hoje (ou até ao fim, ou até à véspera da interrupção), sem os dias especiais |
| `diasComRegisto` | Dias previstos com registo submetido, validado ou devolvido ainda no prazo de correção |
| `diasEmFalta` | Dias previstos sem registo e com o prazo de 3 dias já passado. Os dias ainda no prazo **não** contam |
| `assiduidade` | `diasComRegisto ÷ (diasComRegisto + diasEmFalta)`, em %; `null` se não houver dias |
| `pontualidade` | Registos feitos no prazo ÷ total de registos, em % |
| `horasPrevistas` | `horasSemanais × dias decorridos ÷ 7` |
| `horasExtra` | Horas validadas em dias fora dos dias de trabalho |
| `pontualidadeChegada` (5A) | Registos com "Marcar presença" sem `ATRASO` ÷ registos com "Marcar presença", em %; `null` sem entradas |
| `avisos` (5A) | Número de registos com cada aviso (todos os tipos, 0 quando não há) |
| `registos.faltas`, `registos.abertos` (5A) | Registos `FALTA` e `ABERTO`. Nenhum dos dois conta como presença |
| `atividades` (2026-11-15) | Plano de atividades: `total` sem as canceladas; `percentagemCumprida` = validadas ÷ (atividades com prazo passado ou já decididas), `null` sem base |

## Como testar (resumo)

1. **Confirmação:** confirmar uma oferta → `GET /api/estagios/meu` → `EM_PREPARACAO` com pendências.
2. **Preparação:** a empresa prepara, a coordenação atribui o orientador e valida os documentos.
3. **Início:** até 1 h depois (ou 5 s no e2e) o estágio fica `EM_CURSO`.
4. **Dia a dia:** registar o dia → o supervisor devolve → o estudante corrige → o supervisor valida.
5. **Plano:** a empresa grava o plano antes do início → o estudante entrega → o supervisor valida (percurso completo em `scripts/e2e-plano.sh`).
6. **Resumo:** `GET /resumo`.

O percurso completo está em `scripts/e2e-fase4.sh`.

## Contactos no detalhe do estágio (2026-11-21)

`EstagioResponse.contactos`: `estudante`, `supervisor`, `orientador` (telefones) e `emergencia` (`nome`, `parentesco`, `telefone`) do estagiário. A emergência vai ao próprio, à coordenação e ao ADMIN sempre; à empresa, ao supervisor e ao orientador só com o estágio `EM_PREPARACAO` ou `EM_CURSO`. Nos outros casos a chave `emergencia` é omitida.


## Contagens dos cartões (coordenação)

`GET /api/estagios/contagens` (ADMIN, INSTITUICAO) com os mesmos filtros da lista, menos `estado` e `avaliacao`. Devolve `{ "emPreparacao", "aDecorrer", "aEsperaDaNota", "avaliados", "interrompidos" }`: cada número é o total da lista com esse cartão (`estado=EM_PREPARACAO`, `EM_CURSO`, `CONCLUIDO&avaliacao=pendente`, `CONCLUIDO&avaliacao=fechada`, `INTERROMPIDO`).

Na lista da coordenação, cada estágio traz `notaFinal`: a nota da avaliação `FECHADA`, ou `null`.
