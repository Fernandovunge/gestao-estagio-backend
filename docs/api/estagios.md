# Estágio e acompanhamento — `/api/estagios` (Fases 4 e 5A)

[← Guia da API](README.md)

O estágio nasce **automaticamente** quando o estudante confirma uma oferta (`POST /api/candidaturas/{id}/confirmar`).

| Quem | O que faz |
|---|---|
| Empresa | Prepara o estágio |
| Coordenação | Atribui o orientador |
| Estudante | Regista o dia a dia |
| Supervisor | Valida os registos e dá tarefas |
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
- `Documentos por validar: …`

**Atrasado** (`atrasado: true`): ainda em preparação, a data de início já passou e há pendências.

## Quem vê o quê

| Perfil | Estágios que vê | Pode fazer |
|---|---|---|
| ESTUDANTE | O seu | "Cheguei"/"Saí", registos, concluir tarefas, pedir interrupção |
| EMPRESA | Os da sua empresa | Preparação, horário, trocar supervisor, data de fim, pedir interrupção |
| SUPERVISOR | Aqueles em que é o supervisor **atual** | Validar, devolver e marcar falta, dias especiais, tarefas, horário |
| ORIENTADOR | Aqueles em que é o orientador atual | Observações; num **estágio externo**, também o que o supervisor faria, o horário e a data de fim (ver [estagios-externos.md](estagios-externos.md)) |
| INSTITUICAO | Os dos estudantes da sua instituição | Orientador, interromper, responder a pedidos |
| ADMIN | Todos | Só leitura |

Um estágio (ou registo, tarefa, observação…) fora do alcance de quem pede dá **404**.

## Rotas

| Verbo | Rota | Acesso |
|---|---|---|
| GET | `/api/estagios?estado=&atrasado=&semOrientador=&interrupcaoPedida=&termo=&cursoId=&orientadorId=&page=&size=` | Todos (cada um vê os seus; os filtros a partir de `semOrientador` só para a coordenação e o ADMIN) |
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
| POST | `/api/dias-especiais/lote` · `/api/tarefas/lote` | SUPERVISOR, ORIENTADOR (só externos) |
| GET · POST | `/api/estagios/{id}/tarefas` | Todos (`?estado=`) · SUPERVISOR |
| GET · PUT | `/api/tarefas/{id}` | Todos · SUPERVISOR |
| POST | `/api/tarefas/{id}/concluir` | ESTUDANTE, SUPERVISOR |
| POST | `/api/tarefas/{id}/reabrir` · `/cancelar` | SUPERVISOR |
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

## Presença: "Cheguei" e "Saí" (Fase 5A)

O estudante **não escreve as horas**. Carrega em dois botões, e a hora vem sempre do servidor.

| Passo | Rota | O que acontece |
|---|---|---|
| Estado do dia | `GET /{id}/presenca/hoje` | `{ data, diaDeTrabalho, diaEspecial, registo }`. `registo` é null se ainda não entrou |
| **Cheguei** | `POST /{id}/presenca/entrada` com `{ "latitude": -8.81, "longitude": 13.23, "precisaoMetros": 10 }` (tudo opcional) | Cria o registo do dia em **`ABERTO`**, com a hora de entrada e o horário em vigor copiado. Responde **201** |
| **Saí** | `POST /{id}/presenca/saida` com `{ "atividades": "…", "tarefaIds": [7], "latitude": …, "longitude": …, "precisaoMetros": … }` | Fecha o registo: horas = saída − entrada (menos a pausa se passar de 6 h), arredondadas à meia hora **para baixo**, no máximo 12. Fica **`SUBMETIDO`** |
| **Saída esquecida** | `PUT /api/registos/{id}/saida` com `{ "horaSaida": "17:00", "atividades": "…" }` | Só para um registo `ABERTO`, dentro do prazo de 3 dias. Fica com o aviso `SAIDA_MANUAL` |
| **Não marcou nada** | `POST /{id}/registos` (registo tardio, abaixo) | Só para dias passados. Fica com o aviso `SEM_MARCACAO` |

**Localização** (só no momento dos botões; não há seguimento):
- **O que fica guardado:** as coordenadas e a distância ao local, **só nos dias presenciais**. Num dia remoto (ou num dia não presencial de um estágio híbrido), as coordenadas enviadas são descartadas.
- **Quem as vê:** **só** o supervisor do estágio, a coordenação e o ADMIN. O estudante, a empresa e o orientador veem só os avisos (`entrada`/`saida` vêm `null`).

**Avisos** (`avisos`) — **não bloqueiam nada**; quem decide é o supervisor:

| Aviso | Quando |
|---|---|
| `ATRASO` | "Cheguei" depois da hora de entrada + 15 min (`app.estagios.tolerancia-minutos`), num dia de trabalho |
| `SAIDA_ANTECIPADA` | "Saí" antes da hora de saída − 15 min |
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
- 422 `Ainda não marcou a entrada hoje.` (também numa "Saí" depois da meia-noite: o dia anterior fica `ABERTO` e completa-se com a saída manual)
- 422 `Esteve menos de meia hora; não é possível fechar o dia.`
- 422 `Só é possível registar a saída de um dia em aberto.`
- 422 `A hora de saída tem de ser depois da entrada.`
- 422 `A hora de saída não pode ser no futuro.` (saída esquecida)

**As horas de um dia marcado não se mudam à mão:** um `PUT /api/registos/{id}` num registo com "Cheguei" muda só as atividades e as tarefas; o campo `horas` é ignorado.

**Limitação:** a localização do telemóvel pode ser falsificada por quem souber. A garantia final é o supervisor, que está no local.

---

## Registo diário

### `POST /api/estagios/{id}/registos` — Registo tardio (estudante)

Desde a Fase 5A, serve só para **dias passados sem marcação**: para hoje dá 422 `Para hoje use a marcação de entrada e saída.` Fica com o aviso `SEM_MARCACAO`.

```json
{ "data": "2026-11-10", "atividades": "Implementei o ecrã de login.", "horas": 7.5, "tarefaIds": [7] }
```

- `atividades`: de 10 a 2000 caracteres.
- `horas`: de 0,5 a 12, em meias horas.
- `tarefaIds`: opcional; só tarefas `ABERTA` deste estágio.
- Responde **201** com o registo:

```json
{ "id": 21, "data": "2026-11-10", "atividades": "…", "horas": 7.5, "estado": "SUBMETIDO",
  "noPrazo": true, "diaDeTrabalho": true, "comentarioDevolucao": null,
  "submetidoEm": "…", "devolvidoEm": null, "validadoEm": null, "prazoCorrecao": null,
  "tarefas": [ { "id": 7, "nome": "Ecrã de login" } ] }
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
| 422 | `Só pode ligar tarefas abertas deste estágio.` | |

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
    "tarefas": ["Ecrã de login"], "submetidoEm": "2027-02-01T17:10:00Z" } ]
```

### `POST /api/registos/validar-lote`

`{ "registoIds": [51, 52, 60] }` — de 1 a 100 registos, de estágios diferentes. **Tudo ou nada:** se algum não existir, não estiver submetido ou não for de um estágio que acompanha, nenhum é validado.

| Código | Mensagem |
|---|---|
| 400 | `Indique os registos a validar.` · `No máximo 100 registos de cada vez.` |
| 422 | `Alguns registos não podem ser validados: 52, 60.` |

## Ações para vários estágios — `POST /api/tarefas/lote` e `POST /api/dias-especiais/lote`

A mesma tarefa, ou o mesmo dia especial, em vários estágios de uma vez (de 1 a 50). O supervisor usa os seus estágios; o orientador, só os externos. Cada estágio segue as mesmas regras da criação individual.

```json
{ "estagioIds": [3, 4, 7], "titulo": "Relatório semanal", "descricao": "Resumo da semana.", "dataPrevista": "2027-02-12" }
{ "estagioIds": [3, 4, 7], "data": "2027-02-15", "tipo": "FERIADO_DISPENSA", "nota": "Feriado municipal" }
```

- **201:** a lista do que foi criado (uma tarefa ou um dia em cada estágio).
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

## Tarefas — conclusão por silêncio

O supervisor cria a tarefa com `{ "titulo": "…3 a 150…", "descricao": "…", "dataPrevista": "2026-11-13" }`. A data prevista não pode ser anterior a hoje.

| Ação | Quem | Efeito |
|---|---|---|
| `concluir` | Estudante | Passa logo a `CONCLUIDA`. `noPrazo` = concluída até ao fim do dia previsto (hora de Luanda). O supervisor pode **reabrir durante 3 dias** (`podeReabrirAte`) |
| `concluir` | Supervisor | `CONCLUIDA` definitiva (`podeReabrirAte: null`) |
| `reabrir` | Supervisor | `{ "motivo": "…" }`. Volta a `ABERTA`, `reaberturas + 1`; possível mesmo com o estágio terminado — nesse caso a tarefa reaberta ainda pode ser concluída ou cancelada |
| `cancelar` | Supervisor | `{ "motivo": "…" }`. Só tarefas abertas |

Assim o supervisor **não precisa de aprovar todas as tarefas**: só intervém quando há algo errado.

`GET /api/tarefas/{id}` mostra a tarefa, os registos ligados e o histórico (`CRIADA`, `CONCLUIDA`, `REABERTA`, `CANCELADA`).

**Erros:**
- 422 `A tarefa não está aberta.`
- 422 `Só é possível alterar tarefas abertas.`
- 422 `Só é possível reabrir tarefas concluídas pelo estudante há menos de 3 dias.`
- 422 `A data prevista não pode ser anterior a hoje.`
- 422 `O estágio já terminou.`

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
| `emRisco`, `motivoRisco` | Só em curso: `HORAS` se as horas validadas ficam abaixo de 80% das esperadas; senão `ASSIDUIDADE` se a assiduidade fica abaixo de 85% |

Os dados de todos os estágios vêm com uma consulta por tabela (estágios com o estudante, a empresa e o supervisor, registos, pedidos de interrupção abertos, dias especiais, tarefas, avaliações, relatórios, fichas).

## Resumo — `GET /api/estagios/{id}/resumo`

É calculado no momento e alimenta a nota base da Fase 5.

```json
{
  "diasPrevistos": 14, "diasComRegisto": 12, "faltasJustificadas": 1, "diasEmFalta": 1,
  "assiduidade": 92.3, "pontualidade": 100.0,
  "horasValidadas": 88.0, "horasSubmetidas": 96.0, "horasPrevistas": 85.7, "horasExtra": 4.0,
  "registos": { "submetidos": 1, "validados": 11, "devolvidos": 0, "devolvidosNaoCorrigidos": 0 },
  "tarefas": { "atribuidas": 5, "concluidas": 3, "concluidasNoPrazo": 2, "canceladas": 0, "abertasAtrasadas": 1, "reaberturas": 1 },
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
| `pontualidadeChegada` (5A) | Registos com "Cheguei" sem `ATRASO` ÷ registos com "Cheguei", em %; `null` sem entradas |
| `avisos` (5A) | Número de registos com cada aviso (todos os tipos, 0 quando não há) |
| `registos.faltas`, `registos.abertos` (5A) | Registos `FALTA` e `ABERTO`. Nenhum dos dois conta como presença |

## Como testar (resumo)

1. **Confirmação:** confirmar uma oferta → `GET /api/estagios/meu` → `EM_PREPARACAO` com pendências.
2. **Preparação:** a empresa prepara, a coordenação atribui o orientador e valida os documentos.
3. **Início:** até 1 h depois (ou 5 s no e2e) o estágio fica `EM_CURSO`.
4. **Dia a dia:** registar o dia → o supervisor devolve → o estudante corrige → o supervisor valida.
5. **Tarefas:** o supervisor cria uma tarefa → o estudante conclui → o supervisor reabre.
6. **Resumo:** `GET /resumo`.

O percurso completo está em `scripts/e2e-fase4.sh`.
