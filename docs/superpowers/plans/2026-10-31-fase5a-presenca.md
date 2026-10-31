# Fase 5A — Presença — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Entrada e saída com a hora do servidor e a localização, horário, modalidade e local definidos pela empresa, avisos para o supervisor, "Marcar falta" e o mínimo de 80 h na preparação.

**Architecture:**
- **Classes puras**, testáveis sem base de dados:
  - `Geo`: Haversine;
  - `CalculoHoras`: horas do dia e horas do horário;
  - `Avisos`: os avisos de um registo.
- **`PresencaService`:** entrada, saída, saída manual e "hoje".
- **`RegistoService`** ganha a falta, a regra do registo tardio e a privacidade das coordenadas.
- **`EstagioService`** ganha a preparação nova e o `PATCH /horario`.
- **`ResumoEstagio`** passa a tratar `ABERTO` e `FALTA` e a calcular a pontualidade de chegada.

**Tech Stack:** Spring Boot 4.1.1, Java 21, JPA, Flyway, JUnit 5 + Mockito + AssertJ, e2e em bash.

**Spec:** `docs/superpowers/specs/2026-10-30-fase5-presenca-avaliacao-design.md` (§1–§3, decisões D4–D9)

## Global Constraints

- **Migração:** `V19__presenca.sql`. A V17 e a V18 pertencem à branch `fase3-coordenacao-documentos`, de outra sessão.
- **Base de dados dos testes:** `gestao_estagios_fase5`, nunca a do `.env`. A V19 não pode chegar à base `gestao_estagios` antes da V17/V18 (o Flyway recusaria arrancar). Por isso:
  - criar a base uma vez com `psql … -c "create database gestao_estagios_fase5"`;
  - correr **todos** os comandos Maven com `SPRING_DATASOURCE_URL=jdbc:postgresql://$DB_HOST:$DB_PORT/gestao_estagios_fase5 ./mvnw -o …`;
  - os e2e já usam bases próprias.
- **Maven:** sempre `./mvnw -o`.
- **Hora:** "hoje" e "agora" vêm sempre do `Clock` injetado, em `RegrasVaga.LUANDA`.
- **Configuração:**
  - `app.estagios.tolerancia-minutos: 15`, em `EstagiosProperties.toleranciaMinutos`;
  - `app.avaliacao.horas-minimas: 80`, numa classe nova `AvaliacaoProperties` (`horasMinimas`), já com o prefixo da 5B.
- **Mensagens 422/409 exatas:** as das spec §1–§3, repetidas em cada tarefa.
- **Erros:** formato `{"mensagem": "..."}`; fora do alcance responde 404, como na Fase 4.
- **Commits:** terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Nunca adicionar `.env`, `EstudanteIdioma.java` nem os ficheiros por guardar do utilizador (`docs/07`, `docs/README.md`, `docs_tcc*`, `docs_back.zip`).
- **Branch:** `fase5a-presenca`.

## Decisões do plano (refinam a spec)

- **Pendências:**
  - O item "Faltam as horas semanais e os dias de trabalho." passa a **`"Falta o horário e os dias de trabalho."`**: aparece quando `horaEntrada` é null ou `diasTrabalho` está vazio.
  - Acrescenta-se **`"Falta o local do estágio."`**, quando `modalidade` é null, ou quando não é `REMOTO` e não há local.
  - Um estágio novo tem 6 pendências: supervisor, orientador, datas, horário, local e documentos.
  - **Estágios da Fase 4:** os que já estão `EM_CURSO` não são afetados, porque as pendências só contam em `EM_PREPARACAO`.
- **Avisos:** são guardados como texto (`"ATRASO,FORA_DO_LOCAL"`) através de um `AttributeConverter<Set<Aviso>, String>`, por ordem do enum, como `DiasTrabalhoConverter`.
- **Horas diárias do horário** = `horaSaida − horaEntrada − pausa`, em horas, arredondadas a 0,5 para baixo.
  - Horas semanais = horas diárias × nº de dias de trabalho, arredondadas a 0,5.
  - Horas previstas = horas diárias × nº de dias de trabalho entre `dataInicio` e `dataFim`.
- **Dia do registo:** o dia de uma entrada é a data de Luanda de `entradaEm`; a "saída" tem de acontecer no mesmo dia de Luanda.
- **Estado `ABERTO`:** não aparece em `validar`, `devolver` nem no lote. Para essas ações, `ABERTO` dá 422 `"Só é possível decidir registos submetidos."`, tal como hoje.
- **Editar com `PUT /api/registos/{id}`:**
  - `ABERTO` → 422 `"Feche o dia com a saída."`;
  - `FALTA` → 422 `"Um registo marcado como falta não pode ser alterado."`

## Review Focus

1. **Entrada perto da meia-noite de Luanda:** uma entrada às 23:50 e uma saída às 00:10 do dia seguinte dão 422, e o registo fica `ABERTO`, sem erro 500.
2. **GPS com precisão enorme:** com `precisaoMetros` de 5000, a margem fica limitada a 100 m.
3. **Estágio da Fase 4 já em curso, sem horário:** a entrada funciona sem avisos de horário e sem verificação de local. Não há `NullPointerException`.
4. **Registo `ABERTO` ou `FALTA` em todos os sítios que leem registos:** resumo, lote, dias especiais, tarefas e observações não rebentam nem os contam como presença.
5. **Dois "Cheguei" ao mesmo tempo:** o segundo dá 409 pelo `unique(estagio_id, data)`, e não 500.

---

### Task 1: Migração, entidades, classes puras e base de testes separada

**Files:**
- Create:
  - `src/main/resources/db/migration/V19__presenca.sql`;
  - `estagios/entity/Modalidade.java`, `Aviso.java`, `AvisosConverter.java`, `LocalEstagio.java` (`@Embeddable`);
  - `estagios/service/Geo.java`, `CalculoHoras.java`;
  - `avaliacao/AvaliacaoProperties.java` (`horasMinimas = 80`).
- Modify:
  - `Estagio.java` (modalidade, `Set<DayOfWeek> diasPresenciais`, `@Embedded LocalEstagio local`, `LocalTime horaEntrada`, `horaSaida`, `Integer pausaMinutos`);
  - `RegistoDiario.java` (campos de presença; `horas` deixa de ser `nullable=false`);
  - `EstadoRegisto` (+`ABERTO`, `FALTA`);
  - `EstagiosProperties` (+`toleranciaMinutos = 15`);
  - `application.yaml`;
  - `ResumoEstagio` (os registos `ABERTO` e `FALTA` não contam como válidos; horas null ignoradas nas somas).
- Test: `GeoTest`, `CalculoHorasTest`, `AvisosConverterTest`; acrescentar casos a `ResumoEstagioTest`.

**SQL (V19):**
```sql
alter table estagio
  add column modalidade varchar(20),
  add column dias_presenciais varchar(80),
  add column local_latitude double precision,
  add column local_longitude double precision,
  add column local_raio_metros int,
  add column hora_entrada time,
  add column hora_saida time,
  add column pausa_minutos int;
alter table registo_diario
  alter column horas drop not null,
  drop constraint if exists registo_diario_horas_check,
  add constraint registo_diario_horas_check check (horas is null or horas between 0.5 and 12),
  add column entrada_em timestamptz,
  add column entrada_latitude double precision,
  add column entrada_longitude double precision,
  add column entrada_distancia_metros int,
  add column saida_em timestamptz,
  add column saida_latitude double precision,
  add column saida_longitude double precision,
  add column saida_distancia_metros int,
  add column hora_entrada_prevista time,
  add column hora_saida_prevista time,
  add column pausa_minutos int,
  add column avisos varchar(200),
  add column motivo_falta varchar(1000);
alter table registo_diario alter column atividades drop not null;
```
- O nome real da restrição de `horas` tem de ser confirmado com `\d registo_diario` na base de testes antes de escrever o `drop constraint`.
- `atividades` passa a poder ser nulo enquanto o registo está `ABERTO`. Na entidade, `atividades` fica `nullable = true`.

**Interfaces:**
- Produces:
  - `enum Modalidade { PRESENCIAL, HIBRIDO, REMOTO }`
  - `enum Aviso { ATRASO, SAIDA_ANTECIPADA, FORA_DO_LOCAL, SEM_LOCALIZACAO, SAIDA_MANUAL, SEM_MARCACAO }`
  - `record LocalEstagio(Double latitude, Double longitude, Integer raioMetros)` como `@Embeddable` (colunas `local_*`).
  - `Geo.distanciaMetros(double lat1, double lon1, double lat2, double lon2) -> int` (Haversine, R = 6 371 000 m, arredondado).
  - **`CalculoHoras`:**
    - `horasDiarias(LocalTime entrada, LocalTime saida, int pausaMinutos) -> BigDecimal` (0,5 para baixo);
    - `horasDoDia(Instant entrada, Instant saida, Integer pausaMinutos) -> BigDecimal`: diferença; se passar de 6 h e houver pausa, subtrai-a; arredonda a 0,5 para baixo e limita a 12.
  - **`RegistoDiario`** (novos campos):
    - `Instant entradaEm, saidaEm`;
    - `Double entradaLatitude, entradaLongitude, saidaLatitude, saidaLongitude`;
    - `Integer entradaDistanciaMetros, saidaDistanciaMetros`;
    - `LocalTime horaEntradaPrevista, horaSaidaPrevista`;
    - `Integer pausaMinutos`;
    - `Set<Aviso> avisos` (com o conversor);
    - `String motivoFalta`.

- [ ] **Step 0:** Create the test database: `psql -h $DB_HOST -p $DB_PORT -U $DB_USER -d postgres -c "create database gestao_estagios_fase5"` (com as variáveis do `.env`). Expected: `CREATE DATABASE` ou "already exists".
- [ ] **Step 1: Write failing tests:**
  - `GeoTest.luandaMarginalAoAeroporto`: (−8.8147, 13.2302) → (−8.8584, 13.2312) dá entre 4800 e 4900 m.
  - `GeoTest.mesmoPontoZero`.
  - `CalculoHorasTest`:
    - `horario8as17ComPausa60Da8`;
    - `diaDe5hNaoDescontaPausa` (08:00–13:00 → 5,0);
    - `diaDe9hDescontaPausa` (08:00–17:10 → 8,0, porque 9 h 10 − 1 h = 8 h 10 → 8,0);
    - `maximo12`;
    - `menosDeMeiaHoraDaZero`.
  - `AvisosConverterTest`: ida e volta, ordem do enum, null e vazio.
  - `ResumoEstagioTest`:
    - `abertoNaoContaComoPresenca`;
    - `faltaContaComoFalta` (dia passado com `FALTA` → `diasEmFalta`);
    - `abertoComHorasNullNaoRebentaAsSomas`.
- [ ] **Step 2:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o -q test -Dtest='GeoTest,CalculoHorasTest,AvisosConverterTest,ResumoEstagioTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement. Em `ResumoEstagio`, um registo é válido se `estado in (SUBMETIDO, VALIDADO)` ou se é `DEVOLVIDO` dentro do prazo. `FALTA` e `ABERTO` nunca são válidos; um dia com `FALTA` passado o prazo é falta, como um dia sem registo. As somas ignoram `horas == null`.
- [ ] **Step 4:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o test`. Expected: tudo PASS (incluindo o `GestaoEstagiosApplicationTests`, que aplica a V19 em `gestao_estagios_fase5`).
- [ ] **Step 5:** Commit `feat(fase5a): migração da presença, cálculo de horas e distância`.

### Task 2: Preparação com horário, modalidade, local e 80 h; mudança de horário

**Files:**
- Modify: `estagios/dto/PreparacaoRequest.java`, `EstagioResponse.java`, `EstagioMapper`, `EstagioService`, `Pendencias`, `EstagioController`, `EventoEstagio` (+`HORARIO_ALTERADO`).
- Create: `estagios/dto/HorarioRequest.java`, `LocalRequest.java`.
- Test: `EstagioServicePreparacaoTest` (adaptar e acrescentar), `PendenciasTest`.

**Interfaces:**
- Produces:
  - **`PreparacaoRequest(Long supervisorId, LocalDate dataInicio, LocalDate dataFim, List<DayOfWeek> diasTrabalho, LocalTime horaEntrada, LocalTime horaSaida, Integer pausaMinutos /*null→60*/, Modalidade modalidade, List<DayOfWeek> diasPresenciais, LocalRequest local)`**
    - **Sai:** `horasSemanais`.
    - **Validação 400:** `@NotNull` em `horaEntrada`, `horaSaida` e `modalidade`; `@Min(0) @Max(180)` na pausa.
  - **`LocalRequest(Double latitude, Double longitude, Integer raioMetros /*null→300*/)`**: latitude de −90 a 90, longitude de −180 a 180, raio de 100 a 2000 (400 fora disso).
  - **`HorarioRequest(LocalTime horaEntrada, LocalTime horaSaida, Integer pausaMinutos)`**
  - **`EstagioResponse`** ganha `horaEntrada`, `horaSaida`, `pausaMinutos`, `modalidade`, `diasPresenciais` e `local`. O `local` só vai para o supervisor, a empresa, a coordenação e o ADMIN, e é null para o estudante e o orientador; por isso o mapper passa a receber `boolean verLocal`. Mantém `horasSemanais`, agora calculado.
  - **`EstagioService.alterarHorario(Long id, HorarioRequest, Authentication) -> EstagioResponse`**: empresa ou supervisor do estágio, só em `EM_CURSO`; histórico `HORARIO_ALTERADO` com `"08:00–17:00 → 07:30–16:30"`.
  - **`PATCH /api/estagios/{id}/horario`**, com `@PreAuthorize("hasAnyRole('EMPRESA','SUPERVISOR')")`. Precisa de `AcessoEstagio.daEmpresaOuSupervisor`.
  - **Mensagens 422:**
    - `"A hora de saída tem de ser depois da hora de entrada."`
    - `"O horário dá X horas semanais; deve estar entre 4 e 60."` (X com 1 casa, vírgula decimal)
    - `"O estágio prevê X horas; o mínimo é 80."` (X inteiro arredondado para baixo)
    - `"O local do estágio é obrigatório para estágios presenciais ou híbridos."`
    - `"Indique os dias presenciais do estágio híbrido."`
    - `"Os dias presenciais têm de ser dias de trabalho."`
    - `"Esta alteração não é possível no estado atual do estágio."` (`PATCH /horario` fora de `EM_CURSO`)

- [ ] **Step 1: Write failing tests:**
  - `preparaHorarioCalculaHorasSemanais` (08:00–17:00, pausa 60, seg–sex → 40,0);
  - `saidaAntesDaEntrada`;
  - `horasSemanaisForaDos4a60` (08:00–08:30 → 422 com "2,5");
  - `menosDe80HorasPrevistas` (início segunda, fim sexta da mesma semana, 8 h por dia → 40 h → 422 `"O estágio prevê 40 horas; o mínimo é 80."`);
  - `presencialSemLocal422`, `remotoSemLocalAceite`;
  - `hibridoSemDiasPresenciais`, `diasPresenciaisForaDosDeTrabalho`;
  - `alterarHorarioEmCursoPeloSupervisorFicaNoHistorico`;
  - `alterarHorarioEmPreparacao422`.
  - `PendenciasTest`: as 6 pendências de um estágio novo; um remoto sem local não tem a pendência do local; um estágio da Fase 4 (com `horasSemanais`, sem horário) em preparação tem `"Falta o horário e os dias de trabalho."`
- [ ] **Step 2:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o -q test -Dtest='EstagioServicePreparacaoTest,PendenciasTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement. As validações de `preparar` seguem esta ordem: estado → supervisor → datas (Fase 4) → horário → 4–60 → modalidade/local/dias presenciais → 80 h.
- [ ] **Step 4:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase5a): horário, modalidade e local na preparação; mínimo de 80 h`.

### Task 3: Avisos e marcação de entrada e saída

**Files:**
- Create: `estagios/service/Avisos.java` (puro), `estagios/service/PresencaService.java`, `estagios/dto/MarcacaoRequest.java` (`Double latitude, Double longitude, Double precisaoMetros`), `SaidaRequest.java` (`atividades` de 10 a 2000, `tarefaIds`, mais os campos de `MarcacaoRequest`), `SaidaManualRequest.java` (`@NotNull LocalTime horaSaida`, `atividades`, `tarefaIds`), `PresencaHojeResponse.java`, `estagios/controller/PresencaController.java`.
- Modify: `RegistoService` (expor `tarefas(...)` e `paraResponse` com privacidade, para usar aqui), `RegistoResponse`.
- Test: `AvisosTest`, `PresencaServiceTest`.

**Interfaces:**
- Produces:
  - **`Avisos.daEntrada(Estagio e, RegistoDiario r, Instant entrada, Double lat, Double lon, Double precisao, int toleranciaMin) -> Set<Aviso>`** e **`Avisos.daSaida(...)`**, que acrescenta ao conjunto. As regras são as da spec §3:
    - **dia de trabalho:** `diasTrabalho` contém o dia da semana;
    - **dia presencial:** `PRESENCIAL`, ou `HIBRIDO` com o dia em `diasPresenciais`;
    - **sem verificação de local:** `REMOTO`, ou `modalidade`/`local` null (estágio da Fase 4);
    - **sem verificação de horário:** `horaEntradaPrevista` null;
    - **`FORA_DO_LOCAL`:** `distancia > raio + min(precisao ?: 0, 100)`;
    - **`ATRASO`:** hora local de Luanda da entrada > `horaEntradaPrevista` + tolerância. Exatamente na tolerância **não** é atraso.
  - **`PresencaService`:**
    - `entrada(Long estagioId, MarcacaoRequest, Authentication) -> RegistoResponse` (201);
    - `saida(Long estagioId, SaidaRequest, Authentication) -> RegistoResponse`;
    - `saidaManual(Long registoId, SaidaManualRequest, Authentication) -> RegistoResponse`;
    - `hoje(Long estagioId, Authentication) -> PresencaHojeResponse(LocalDate data, boolean diaDeTrabalho, boolean diaEspecial, RegistoResponse registo /*null se ainda não entrou*/)`.
  - **Rotas:** `GET /api/estagios/{id}/presenca/hoje` (ESTUDANTE), `POST /api/estagios/{id}/presenca/entrada` (201), `POST /api/estagios/{id}/presenca/saida`, `PUT /api/registos/{id}/saida`.
  - **`RegistoResponse`** ganha:
    - `entradaEm`, `saidaEm`, `horaEntradaPrevista`, `horaSaidaPrevista`;
    - `List<Aviso> avisos`, `motivoFalta`;
    - `PresencaLocal entrada`, `PresencaLocal saida`, com `record PresencaLocal(Double latitude, Double longitude, Integer distanciaMetros)`.
    - `entrada` e `saida` são null quando quem pede não pode ver as coordenadas.
    - Passa a haver `RegistoService.paraResponse(RegistoDiario, boolean verLocalizacao)`. O `paraResponse(RegistoDiario)` antigo chama a nova versão com `false`.
  - **Mensagens:**
    - 422 `"O estágio não está em curso."`
    - 422 `"Hoje não está dentro do período do estágio."`
    - 422 `"Hoje está marcado como dia especial."`
    - 409 `"Já marcou a entrada hoje."` (também quando a corrida bate no `unique`)
    - 422 `"Ainda não marcou a entrada hoje."`
    - 422 `"Esteve menos de meia hora; não é possível fechar o dia."`
    - 422 `"Só é possível registar a saída de um dia em aberto."` (saída manual de um registo que não está `ABERTO`)
    - 422 `"O prazo para registar este dia terminou."` (saída manual fora do prazo)
    - 422 `"A hora de saída tem de ser depois da entrada."`

- [ ] **Step 1: Write failing tests:**
  - `AvisosTest`:
    - `atrasoSoDepoisDaTolerancia` (08:15 não, 08:16 sim, com previsto 08:00);
    - `foraDoLocalComMargemDePrecisao` (raio 300, distância 350, precisão 60 → não; precisão 5000 → margem 100 → não; distância 450 → sim);
    - `semLocalizacaoNumDiaPresencial`;
    - `remotoNuncaVerificaLocal`;
    - `hibridoDiaNaoPresencialNaoVerificaLocal`;
    - `estagioFase4SemHorarioSemAvisos`;
    - `saidaAntecipada`;
    - `diaForaDosDiasDeTrabalhoSemAvisosDeHorario`.
  - `PresencaServiceTest` (Clock fixo):
    - `entradaCriaAbertoComHorarioCopiado`;
    - `segundaEntrada409`;
    - `entradaEmDiaEspecial422`;
    - `entradaForaDoPeriodo422`;
    - `saidaFechaComHorasEAtividades` (08:02→17:05, pausa 60 → 8,0; `SUBMETIDO`; `noPrazo`);
    - `saidaSemEntrada422`;
    - `saidaNoDiaSeguinte422EFicaAberto` (entrada 2026-11-10T22:50Z = 23:50 Luanda; saída 2026-11-10T23:10Z = dia 11 em Luanda → 422);
    - `saidaMenosDeMeiaHora422`;
    - `saidaManualDentroDoPrazoMarcaSaidaManual`;
    - `saidaManualForaDoPrazo422`;
    - `hojeMostraORegistoAberto`;
    - `estudanteNaoVeCoordenadasSupervisorVe`.
- [ ] **Step 2:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o -q test -Dtest='AvisosTest,PresencaServiceTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement. A entrada usa `acesso.doEstudante` (bloqueio da linha) e `saveAndFlush`, apanhando `DataIntegrityViolationException` → 409. A distância só se calcula quando o estágio tem local e o pedido traz coordenadas.
- [ ] **Step 4:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase5a): marcação de entrada e saída com localização e avisos`.

### Task 4: Registo tardio, "Marcar falta", edição e privacidade nas listas

**Files:**
- Modify: `RegistoService`, `RegistoController`, `TarefaService.detalhe` (usa `paraResponse(r, false)`).
- Create: `estagios/dto/FaltaRequest.java` (`@NotBlank @Size(min=5,max=1000) motivo`).
- Test: `RegistoServiceTest`.

**Interfaces:**
- Produces:
  - **`RegistoService.criar`** (registo tardio):
    - se `data == hoje` → 422 `"Para hoje use a marcação de entrada e saída."`;
    - grava o aviso `SEM_MARCACAO`.
  - **`RegistoService.marcarFalta(Long registoId, FaltaRequest, Authentication) -> RegistoResponse`** (supervisor):
    - `ABERTO` ou `SUBMETIDO` → `FALTA`, com `motivoFalta`, `decididoPor` e `validadoEm` null;
    - `VALIDADO` → 422 `"Um registo validado não pode ser marcado como falta."`;
    - `FALTA` ou `DEVOLVIDO` → 422 `"Só é possível marcar falta em registos em aberto ou submetidos."`
  - **`POST /api/registos/{id}/falta`**, com `hasRole('SUPERVISOR')`.
  - **`RegistoService.editar`:**
    - `ABERTO` → 422 `"Feche o dia com a saída."`;
    - `FALTA` → 422 `"Um registo marcado como falta não pode ser alterado."`
  - **`RegistoService.listar` e o resto das respostas:** `verLocalizacao` = quem pede é o supervisor do estágio (`acesso.ehSupervisor`), coordenação (`acesso.ehCoordenacao`, que passa a público) ou ADMIN.

- [ ] **Step 1: Write failing tests:**
  - `registoTardioParaHoje422`
  - `registoTardioTemSemMarcacao`
  - `marcarFaltaEmSubmetido`
  - `marcarFaltaEmAberto`
  - `marcarFaltaEmValidado422`
  - `faltaNaoSeEdita`
  - `abertoNaoSeEditaPeloPut`
  - `listarParaEstudanteSemCoordenadas`
  - `listarParaSupervisorComCoordenadas`
  - `loteComAbertoFalha` (o id `ABERTO` aparece na lista dos inválidos)
- [ ] **Step 2:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o -q test -Dtest=RegistoServiceTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase5a): marcar falta, registo tardio só para dias passados, coordenadas só para quem pode`.

### Task 5: Resumo com a pontualidade de chegada e os avisos

**Files:**
- Modify: `ResumoEstagio`, `ResumoResponse`.
- Test: `ResumoEstagioTest`.

**Interfaces:**
- Produces:
  - `ResumoResponse` ganha `Double pontualidadeChegada` e `Map<Aviso, Integer> avisos` (todos os tipos, com 0 quando não há).
  - **`pontualidadeChegada`** = registos com `entradaEm != null` e sem `ATRASO` ÷ registos com `entradaEm != null`, em %, com 1 casa decimal; `null` sem entradas. O `pontualidade` de prazo existente mantém-se.
  - **`registos`** ganha `int faltas` (estado `FALTA`) e `int abertos`.

- [ ] **Step 1: Write failing tests:** `pontualidadeChegadaContaSoDiasComEntrada` (3 entradas, 1 com `ATRASO` → 66,7), `semEntradasPontualidadeChegadaNull`, `avisosContados`, `faltasEAbertosContados`.
- [ ] **Step 2:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o -q test -Dtest=ResumoEstagioTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase5a): pontualidade de chegada e avisos no resumo`.

### Task 6: e2e da 5A, adaptação do e2e da Fase 4 e documentação

**Files:**
- Create:
  - `scripts/e2e-fase5a.sh` (base de `e2e-fase4.sh`; base de dados `gestao_estagios_e2e_f5a`);
  - a secção "Presença" em `docs/api/estagios.md`.
- Modify:
  - `scripts/e2e-fase4.sh`: a preparação nova, com `horaEntrada` `"08:00"`, `horaSaida` `"17:00"`, `pausaMinutos` 60, `modalidade` `REMOTO`, os 7 dias, e `dataFim` = +60 (que dá 8 h × 61 dias ≥ 80). Pendências iniciais: 6. Os registos continuam a ser feitos como registo tardio, para dias passados.
  - `docs/02`: as decisões D4–D9, com as alternativas consideradas;
  - `docs/03`: V19 e o modelo de dados;
  - `docs/04`: o fluxo da presença, com um diagrama;
  - `docs/05`: a tolerância e as horas mínimas;
  - `docs/06`: e2e-fase5a e o número de testes;
  - `docs/07`;
  - o histórico em `docs/README.md`. **Atenção:** este ficheiro e `docs/07` têm alterações do utilizador por guardar. Ler o estado atual antes de editar e incluir só as próprias alterações no commit, com `git add -p` não interativo, ou seja, `git apply --cached` de um patch só com os nossos hunks. Se não for possível separar, deixar esses dois ficheiros para o fim e perguntar ao utilizador.

**Passos do e2e da 5A** (hoje = T):
1. Contas, empresa, supervisor, orientador, estudante, documentos e candidatura confirmada, como no e2e-fase4.
2. **Preparação:** `PRESENCIAL`, local (−8.8147, 13.2302) com raio 300, horário 08:00–17:00 com pausa 60, os 7 dias, até T+60. 201/200 com `horasSemanais` 56,0.
   - Antes disso, uma preparação com `dataFim` = T+1 dá 422 com a mensagem das 80 h.
3. **Início:** validar os documentos → a tarefa automática inicia o estágio.
4. **Entrada:** `GET /presenca/hoje` sem registo → `POST /presenca/entrada` dentro do raio (−8.8150, 13.2305) → 201, `ABERTO`. Uma segunda entrada dá 409.
5. **Saída:** `POST /presenca/saida` com a localização longe (−8.8584, 13.2312) → `SUBMETIDO`, com `FORA_DO_LOCAL` nos avisos. O estudante não vê `entrada` e `saida`; o supervisor vê-as, com `distanciaMetros`.
6. **Atraso:** por SQL, `entrada_em` do registo de hoje passa para hoje às 09:30 (Luanda) e `avisos` é limpo. Uma nova regra só se testa com uma marcação nova, por isso o atraso é verificado nos testes unitários; aqui confirma-se que a resposta mostra `horaEntradaPrevista` `"08:00:00"`.
7. **Registo tardio:** para T−1 → 201 com `SEM_MARCACAO`; para T → 422.
8. **Falta:** o supervisor marca falta no registo de T−1 → `FALTA`. Um `PUT` desse registo pelo estudante dá 422.
9. **Horário:** o supervisor faz `PATCH /horario` para 07:30–16:30 → 200, com `HORARIO_ALTERADO` no histórico.
10. **Resumo:** `pontualidadeChegada` não é null; `avisos.FORA_DO_LOCAL` == 1; `registos.faltas` == 1.

- [ ] **Step 1:** Write `scripts/e2e-fase5a.sh` and adapt `scripts/e2e-fase4.sh`.
- [ ] **Step 2:** Run `bash scripts/e2e-fase5a.sh && bash scripts/e2e-fase4.sh`. Expected: `TODOS OS PASSOS OK` nos dois.
- [ ] **Step 3:** Run `bash scripts/e2e-fase1.sh && bash scripts/e2e-fase2.sh && bash scripts/e2e-fase3.sh && bash scripts/e2e-seguranca.sh`. Expected: todos OK.
- [ ] **Step 4:** Write the docs.
- [ ] **Step 5:** Commit `test(fase5a): e2e da presença; e2e da Fase 4 com a preparação nova; docs`.
