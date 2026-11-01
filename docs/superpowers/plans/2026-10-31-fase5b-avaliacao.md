# Fase 5B — Avaliação — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Avaliar o estágio segundo o regulamento do INSUTEC:
- ficha oficial da empresa (8 critérios de 1 a 5), com sugestões automáticas de assiduidade e pontualidade;
- relatório final em PDF, classificado pelo orientador nos critérios a) a g);
- h) = ficha × 4;
- fecho com nota, resultado e parecer;
- reabertura pela coordenação.

**Architecture:**
- **Pacote novo `avaliacao/`:** entidades, repositórios, `AcessoAvaliacao` (quem vê e faz o quê; 404 fora do alcance) e serviços por assunto (`FichaService`, `RelatorioService`, `ClassificacaoService`, `ConsultaAvaliacaoService`).
- **Classes puras:** `SugestaoFicha` (escalões), `NotaFinal` (média pesada de A–H, com pesos reajustados) e `Prazos` (prazos calculados a partir das datas do estágio).
- **Criação:** a avaliação é criada em `TransicoesEstagio.iniciarSePronto`, na mesma transação.

**Tech Stack:** Spring Boot 4.1.1, Java 21, JPA, Flyway, JUnit 5 + Mockito + AssertJ, e2e em bash.

**Spec:** `docs/superpowers/specs/2026-10-30-fase5-presenca-avaliacao-design.md` (§4–§9; decisões D1–D3, D10–D14)

## Global Constraints

- **Branch:** `fase5b-avaliacao`, criada a partir de `fase5a-presenca`.
- **Migração:** `V20__avaliacao.sql`.
- **Base de testes:** `SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/gestao_estagios_fase5 ./mvnw -o …`, como na 5A. Nunca a base do `.env`.
- **Hora:** `Clock` injetado; datas em `RegrasVaga.LUANDA`. Um prazo `D` termina no fim do dia `D` (Luanda).
- **Configuração** (`AvaliacaoProperties`, prefixo `app.avaliacao`; `horasMinimas` já existe):
  - `prazo-ficha-dias: 7`
  - `prazo-relatorio-dias: 15`
  - `relatorio-intercalar: false`
  - `nota-aprovacao: 10`
  - `escaloes-sugestao: [95, 85, 75, 60]`
  - `pesos: {A:1,B:1,C:1,D:1,E:1,F:1,G:1,H:1}`
- **Formato de erro e acesso:** `{"mensagem": ...}`; 404 fora do alcance; 422 para regras; 409 para conflitos.
- **Commits:** terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Nunca adicionar `.env`, `EstudanteIdioma.java`, `docs_tcc*` nem `docs_back.zip`. `docs/07` e `docs/README.md` têm alterações do utilizador por guardar: incluir só as nossas linhas (índice construído a partir de `HEAD`, como na 5A).

## Decisões do plano (refinam a spec)

- **A avaliação nasce no início do estágio** (`iniciarSePronto`), e não na conclusão.
  - **Porquê:** o relatório intercalar, quando ligado, é entregue a meio do estágio.
  - **Antes da conclusão** (`EM_CURSO`), a ficha, o relatório final, a classificação e o fecho dão 422 `"A avaliação só começa quando o estágio terminar."`
  - **Estágios já iniciados:** a V20 cria a avaliação de todos os estágios `EM_CURSO` e `CONCLUIDO`.
  - **Estágios `INTERROMPIDO`:** a avaliação continua a existir na base, mas todas as rotas dão 404 `"Este estágio não tem avaliação."`
- **Os prazos não são guardados**: calculam-se em `Prazos` a partir de `dataInicio` e `dataFim`, porque a data de fim pode mudar durante o estágio.
- **Ficheiros:** `spring.servlet.multipart.max-file-size` sobe para `10MB` (`max-request-size` para `11MB`). O limite passa a valer para todos os PDFs; o CV e os documentos continuam pequenos na prática.
- **Horas validadas** = soma das `horas` dos registos `VALIDADO`, por uma query nova em `RegistoDiarioRepository`.
- **Registos por decidir** = registos `SUBMETIDO` e `ABERTO`, por uma query nova.
- **`ResumoService`** passa a expor `ResumoResponse calcular(Estagio e)`, sem verificação de acesso, para as sugestões e a prova da ficha.

## Review Focus

1. **Corrida entre a classificação e a substituição do relatório:** depois de o orientador guardar a primeira classificação, o estudante já não substitui o relatório. Verificar o bloqueio da linha da avaliação, ou o `@Version`.
2. **Fecho sem ficha:** os pesos são reajustados (média de A–G) e a marca `SEM_FICHA` fica gravada; sem `semFicha: true` dá 422.
3. **Visibilidade da nota:** antes de `FECHADA`, o estudante não vê `notaFinal`, os critérios nem o parecer, em nenhuma rota (incluindo a lista `/api/avaliacoes`, que o estudante não usa).
4. **Reaberta e fechada de novo:** a nota e o resultado são recalculados, e o histórico tem `FECHADA`, `REABERTA` e `FECHADA`.
5. **Arredondamento:** 14,25 → 14,3 e 9,95 → 10,0 → `APROVADO`.

---

### Task 1: Migração, entidades, criação da avaliação e cálculos puros

**Files:**
- Create:
  - `V20__avaliacao.sql`;
  - em `avaliacao/entity/`: `Avaliacao`, `EstadoAvaliacao` (`EM_CURSO`, `FECHADA`, `REABERTA`), `ResultadoAvaliacao` (`APROVADO`, `REPROVADO`), `FichaEmpresa`, `RelatorioEstagio`, `TipoRelatorio` (`INTERCALAR`, `FINAL`), `ClassificacaoCriterio`, `CriterioRelatorio` (`A`–`G`), `CriterioFicha` (os 8 da spec §5), `HistoricoAvaliacao`;
  - `avaliacao/repository/*`;
  - `avaliacao/service/Prazos.java`, `SugestaoFicha.java`, `NotaFinal.java`;
  - `empresas/entity/TipoEmpresa.java` (`PUBLICA`, `PRIVADA`).
- Modify:
  - `AvaliacaoProperties` (todas as chaves);
  - `application.yaml` (bloco `app.avaliacao` e multipart);
  - `Empresa` (`tipo`, `localidade`);
  - `TransicoesEstagio.iniciarSePronto` (cria a `Avaliacao`);
  - `RegistoDiarioRepository` (`horasValidadas(Long estagioId) -> BigDecimal` e `countByEstagio_IdAndEstadoIn`);
  - `ResumoService` (`calcular(Estagio)` público).
- Test: `PrazosTest`, `SugestaoFichaTest`, `NotaFinalTest`; acrescentar `iniciaECriaAvaliacao` a `TransicoesEstagioTest`.

**SQL (V20):**
- `alter table empresa add column tipo varchar(20), add column localidade varchar(120);`
- **`avaliacao`:**
  - `id`, `estagio_id` (`bigint unique not null references estagio`), `estado varchar(20) not null`;
  - `nota_final numeric(4,1)`, `resultado varchar(20)`, `motivo_resultado varchar(300)`, `sem_ficha boolean not null default false`;
  - `parecer varchar(4000)`, `horas_validadas numeric(6,1)`;
  - `fechada_em timestamptz`, `fechada_por_id bigint references usuario on delete set null`;
  - `criada_em timestamptz not null`, `versao bigint not null default 0`.
- **`ficha_empresa`:**
  - `id`, `avaliacao_id` (unique, not null, `on delete cascade`);
  - as 8 colunas `smallint check (… between 1 and 5)`: `desempenho`, `rigor_iniciativa`, `dominio_tecnico`, `trabalho_equipa`, `assiduidade`, `pontualidade`, `relacoes_humanas`, `responsabilidade`;
  - `sugestao_assiduidade smallint`, `sugestao_pontualidade smallint`, `comentario varchar(2000)`;
  - `resultado numeric(2,1)`, `horas_total numeric(6,1)`;
  - `submetida_em timestamptz`, `fora_do_prazo boolean not null default false`;
  - `supervisor_id bigint references usuario on delete set null`, `atualizada_em timestamptz not null`.
- **`relatorio_estagio`:**
  - `id`, `avaliacao_id` (`on delete cascade`), `tipo varchar(20)`, com `unique(avaliacao_id, tipo)`;
  - `ficheiro_id bigint not null references ficheiro`, `entregue_em timestamptz not null`, `no_prazo boolean not null`;
  - `comentario_orientador varchar(2000)`, `comentado_em timestamptz`.
- **`classificacao_criterio`:**
  - `id`, `avaliacao_id` (`on delete cascade`), `criterio varchar(1)`, com `unique(avaliacao_id, criterio)`;
  - `nota numeric(3,1) not null check (nota between 0 and 20)`, `comentario varchar(1000)`.
- **`avaliacao_historico`:** `id`, `avaliacao_id` (`on delete cascade`), `evento varchar(30)`, `autor_id`, `detalhe varchar(1000)`, `criado_em`.
- **Backfill:** `insert into avaliacao (estagio_id, estado, criada_em) select id, 'EM_CURSO', now() from estagio where estado in ('EM_CURSO','CONCLUIDO');`

**Interfaces:**
- Produces:
  - **`Prazos`:**
    - `ficha(LocalDate dataFim, AvaliacaoProperties p) -> LocalDate` (fim + 7);
    - `relatorio(...)` (fim + 15);
    - `intercalar(LocalDate inicio, LocalDate fim, p) -> LocalDate`: `inicio + (dias entre inicio e fim)/2 + 7`; `null` se o intercalar estiver desligado;
    - `passou(LocalDate prazo, Instant agora) -> boolean`: verdadeiro quando `agora` é depois do fim do dia `prazo`, em Luanda.
  - **`SugestaoFicha.de(Double percentagem, List<Integer> escaloes) -> Integer`:** ≥ 95 → 5, ≥ 85 → 4, ≥ 75 → 3, ≥ 60 → 2, abaixo → 1; `null` → `null`.
  - **`NotaFinal.calcular(Map<CriterioRelatorio, BigDecimal> aG, BigDecimal h /*null = sem ficha*/, Map<String,Integer> pesos) -> BigDecimal`:** média pesada dos critérios presentes, 1 casa decimal, `HALF_UP`.
  - **`NotaFinal.resultado(BigDecimal nota, int notaAprovacao) -> ResultadoAvaliacao`**
  - **`Avaliacao`**, com `@OneToOne estagio`, `@OneToOne(mappedBy) ficha`, `List<RelatorioEstagio> relatorios` e `List<ClassificacaoCriterio> criterios`, `@Version`.
  - **`AvaliacaoRepository`:**
    - `Optional<Avaliacao> findByEstagio_Id(Long)`;
    - `@Lock(PESSIMISTIC_WRITE) findByEstagioIdParaAtualizar(Long)`;
    - `Page<Avaliacao> pesquisar(Long orientadorId, Long instituicaoId, EstadoAvaliacao estado, Pageable)`: só estágios `CONCLUIDO`; cada filtro null não filtra.

- [ ] **Step 1: Write failing tests:**
  - `PrazosTest`:
    - `fichaSeteDiasDepoisDoFim`, `relatorioQuinzeDias`;
    - `intercalarAoMeioMaisSete` (2026-11-02 a 2027-01-29 → meio 2026-12-16 → 2026-12-23);
    - `intercalarDesligadoNull`;
    - `passouSoDepoisDoFimDoDiaEmLuanda` (prazo 2026-11-20: 2026-11-20T22:59Z não passou; 2026-11-20T23:00Z passou).
  - `SugestaoFichaTest`: os limites 95/94,9/85/84,9/75/60/59,9 e `null`.
  - `NotaFinalTest`:
    - `mediaDosOitoComPesosIguais` (A–G = 14, H = 4 × 4 = 16 → 14,25 → 14,3);
    - `semFichaReajustaPesos` (média de A–G);
    - `pesosDiferentes`;
    - `arredondaMeioParaCima`;
    - `noveVirgulaNoventaECincoAprova` (9,95 → 10,0 → `APROVADO`).
  - `TransicoesEstagioTest.iniciaECriaAvaliacao`: `avaliacaoRepository.save` é chamado com o estado `EM_CURSO`.
- [ ] **Step 2:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o -q test -Dtest='PrazosTest,SugestaoFichaTest,NotaFinalTest,TransicoesEstagioTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o test`. Expected: PASS (com o arranque, que aplica a V20).
- [ ] **Step 5:** Commit `feat(fase5b): tabelas da avaliação, prazos, sugestões e cálculo da nota`.

### Task 2: Acesso e ficha da empresa

**Files:**
- Create: `avaliacao/service/AcessoAvaliacao.java`, `FichaService.java`, `avaliacao/dto/FichaRequest.java`, `FichaResponse.java`, `ProvaPresenca.java`, `DadosEmpresaRequest.java`, `avaliacao/controller/FichaController.java`.
- Test: `AcessoAvaliacaoTest`, `FichaServiceTest`.

**Interfaces:**
- Produces:
  - **`AcessoAvaliacao`.** Usa `AcessoEstagio`; os 404 do estágio passam a `"Este estágio não tem avaliação."`:
    - `Avaliacao paraLeitura(Long estagioId, Authentication)`;
    - `Avaliacao doSupervisor(...)`, `doEstudante(...)`, `doOrientador(...)`, `daCoordenacao(...)`: escrita, com bloqueio da linha da avaliação;
    - `void exigirConcluido(Avaliacao)`: 422 `"A avaliação só começa quando o estágio terminar."`;
    - `void exigirAberta(Avaliacao)`: 422 `"A avaliação está fechada."` quando `FECHADA`.
  - **`FichaRequest(Map<CriterioFicha, Integer> criterios, String comentario /*≤2000*/, DadosEmpresaRequest dadosEmpresa)`**, com `DadosEmpresaRequest(TipoEmpresa tipo, String setorAtividade, String localidade)`.
  - **`FichaResponse`:**
    - cabeçalho: `nomeEstudante`, `numeroEstudante`, `empresa`, `tipo`, `setorAtividade`, `localidade`, `supervisor`, `horasTotal`;
    - `Map<CriterioFicha,Integer> criterios`;
    - `Integer sugestaoAssiduidade`, `sugestaoPontualidade`;
    - `ProvaPresenca prova(diasPrevistos, diasPresentes, faltas, faltasJustificadas, atrasos, Map<Aviso,Integer> avisos, horasValidadas)`;
    - `comentario`, `BigDecimal resultado`, `submetidaEm`, `foraDoPrazo`, `prazo`.
  - **`FichaService`:**
    - `obter(Long estagioId, Authentication)`: supervisor sempre; empresa, estudante, orientador e coordenação só depois de submetida, senão 404 `"A ficha ainda não foi submetida."`. Calcula na hora as sugestões e a prova (`ResumoService.calcular`).
    - `guardar(Long estagioId, FichaRequest, Authentication)`: supervisor; `exigirConcluido` e `exigirAberta`; valores de 1 a 5, senão 422 `"Cada critério tem de estar entre 1 e 5."`. Grava os `dadosEmpresa` na `Empresa`, mas só nos campos vazios. Se já estiver submetida, o histórico regista `FICHA_ALTERADA`.
    - `submeter(Long estagioId, Authentication)`:
      - exige os 8 critérios (422 `"Faltam critérios na ficha: …"`, com os nomes por ordem do enum) e o tipo, o setor e a localidade da empresa (422 `"Faltam dados da empresa: tipo, setor ou localidade."`);
      - grava `submetidaEm`, `resultado` (média com 1 casa decimal, `HALF_UP`), `horasTotal` e `foraDoPrazo` (`Prazos.passou(prazoFicha)`);
      - histórico `FICHA_SUBMETIDA`.
  - **Rotas:** `GET`/`PUT /api/estagios/{id}/avaliacao/ficha` e `POST /api/estagios/{id}/avaliacao/ficha/submeter`.

- [ ] **Step 1: Write failing tests:**
  - `AcessoAvaliacaoTest`: `interrompidoDa404`, `emCursoExigirConcluido422`, `fechadaExigirAberta422`.
  - `FichaServiceTest`:
    - `sugestoesDaPresenca` (assiduidade 96 → 5, pontualidade de chegada 80 → 3);
    - `semDadosSemSugestao`;
    - `valorForaDe1a5`;
    - `submeterSemTodosOsCriterios`;
    - `submeterSemDadosDaEmpresa`;
    - `submeterCalculaResultado` (4,4,4,5,5,4,3,4 → 4,1);
    - `dadosEmpresaSoPreenchemVazios`;
    - `foraDoPrazoMarcado`;
    - `estudanteSoVeDepoisDeSubmetida`;
    - `alterarDepoisDeSubmetidaFicaNoHistorico`.
- [ ] **Step 2:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o -q test -Dtest='AcessoAvaliacaoTest,FichaServiceTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase5b): ficha oficial da empresa com sugestões e prova`.

### Task 3: Relatórios

**Files:**
- Create: `avaliacao/service/RelatorioService.java`, `avaliacao/dto/RelatorioResponse.java`, `ComentarioRequest.java`, `avaliacao/controller/RelatorioController.java`.
- Test: `RelatorioServiceTest`.

**Interfaces:**
- Produces:
  - **`RelatorioService.entregarFinal(Long estagioId, MultipartFile, Authentication) -> RelatorioResponse`** (estudante):
    - `exigirConcluido` e `exigirAberta`;
    - `ValidadorPdf.validar` e `armazenamento.guardarPdf(f, "relatorios", estudante)`;
    - **substituição:** se já existir e ainda não houver classificação → substitui e apaga o ficheiro anterior; com classificação → 422 `"O relatório já está a ser classificado."`;
    - `noPrazo` = `!Prazos.passou(prazoRelatorio)`;
    - histórico `RELATORIO_ENTREGUE`.
  - **`entregarIntercalar(...)`:** só com `relatorioIntercalar=true`, senão 404 `"O relatório intercalar não está ativo."`. Só com o estágio `EM_CURSO` ou `CONCLUIDO`; substitui até ao comentário do orientador.
  - **`comentarIntercalar(Long estagioId, ComentarioRequest(@NotBlank @Size(min=5,max=2000) comentario), Authentication)`** (orientador).
  - **`descarregar(Long estagioId, TipoRelatorio, Authentication) -> ResponseEntity<Resource>`:** estudante, orientador, coordenação e ADMIN. O supervisor e a empresa recebem 404.
  - **Rotas:**
    - `POST` e `GET …/avaliacao/relatorio-final[/ficheiro]`;
    - `POST …/avaliacao/relatorio-intercalar`, `GET …/relatorio-intercalar/ficheiro`, `POST …/relatorio-intercalar/comentario`.

- [ ] **Step 1: Write failing tests:**
  - `entregaNoPrazo`;
  - `entregaTardiaMarcadaForaDoPrazo`;
  - `substituiAntesDaClassificacao` (o ficheiro anterior é apagado);
  - `naoSubstituiDepoisDaClassificacao422`;
  - `antesDoFimDoEstagio422`;
  - `intercalarDesligado404`;
  - `intercalarLigadoDuranteOEstagio`;
  - `supervisorNaoDescarrega404`;
  - `pdfInvalido422`.
- [ ] **Step 2:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o -q test -Dtest=RelatorioServiceTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase5b): relatório final (e intercalar opcional)`.

### Task 4: Classificação, fecho, reabertura e consulta

**Files:**
- Create: `avaliacao/service/ClassificacaoService.java`, `ConsultaAvaliacaoService.java`, `avaliacao/dto/ClassificacaoRequest.java`, `FechoRequest.java`, `MotivoReaberturaRequest.java`, `AvaliacaoResponse.java`, `AvaliacaoResumoResponse.java`, `avaliacao/controller/AvaliacaoController.java`.
- Test: `ClassificacaoServiceTest`, `ConsultaAvaliacaoServiceTest`.

**Interfaces:**
- Produces:
  - **`ClassificacaoRequest(Map<CriterioRelatorio, BigDecimal> criterios /*0–20, meios valores*/, Map<CriterioRelatorio, String> comentarios, String parecer)`:** valores parciais são permitidos. Notas fora de 0–20 ou que não sejam meios valores → 422 `"Cada critério tem de ser de 0 a 20, em meios valores."`
  - **`ClassificacaoService.guardar(Long estagioId, ClassificacaoRequest, Authentication)`** (orientador): `exigirConcluido`, `exigirAberta`; histórico `CLASSIFICACAO_GUARDADA`, só na primeira vez.
  - **`ClassificacaoService.fechar(Long estagioId, FechoRequest(Boolean semFicha, Boolean semRelatorio), Authentication) -> AvaliacaoResponse`** (orientador). Regras **pela ordem** da spec §7:
    1. registos `SUBMETIDO`/`ABERTO` > 0 → 422 `"Há N registos por decidir."`
    2. ficha não submetida:
       - antes do prazo → 422 `"A ficha da empresa ainda não foi submetida."`;
       - depois do prazo e sem `semFicha` → a mesma mensagem;
       - com `semFicha` → segue sem h).
    3. sem relatório final:
       - antes do prazo, ou sem `semRelatorio` → 422 `"O relatório final ainda não foi entregue."`;
       - com `semRelatorio` depois do prazo → `REPROVADO`, motivo `"Relatório não entregue."`, nota null.
    4. critérios em falta → 422 `"Faltam critérios por classificar: B, D."`
    5. parecer com menos de 20 caracteres → 422 `"O parecer é obrigatório."`
    6. calcula a nota com `NotaFinal`. Se `horasValidadas < horasMinimas` → `REPROVADO`, motivo `"Horas insuficientes (X de 80)."` (X com 1 casa decimal).
  - **Ao fechar:** grava `estado FECHADA`, `notaFinal`, `resultado`, `motivoResultado`, `semFicha`, `horasValidadas`, `fechadaEm`, `fechadaPor`; histórico `FECHADA`, com a nota e o resultado.
  - **`ClassificacaoService.reabrir(Long estagioId, MotivoReaberturaRequest(@Size(min=10,max=1000) motivo), Authentication)`** (coordenação):
    - só em `FECHADA`, senão 422 `"Só é possível reabrir uma avaliação fechada."`;
    - passa a `REABERTA` e limpa `fechadaEm`;
    - mantém a nota antiga até ao novo fecho;
    - histórico `REABERTA`, com o motivo.
  - **`AvaliacaoResponse`:**
    - `estado`;
    - prazos: `prazoFicha`, `prazoRelatorio`, `prazoIntercalar`;
    - `fichaSubmetida`, `relatorioFinal` (`RelatorioResponse` ou null), `relatorioIntercalar`;
    - `criterios` (A–G com nota e comentário), `h`, `notaFinal`, `resultado`, `motivoResultado`, `semFicha`, `parecer`, `horasValidadas`, `fechadaEm`;
    - `List<HistoricoAvaliacaoResponse> historico`.
    - **Para o estudante, antes de `FECHADA`:** `criterios`, `h`, `notaFinal`, `resultado`, `motivoResultado` e `parecer` vêm null.
    - **Para o supervisor e a empresa:** os mesmos campos vêm sempre null, e `relatorioFinal` também.
  - **`ConsultaAvaliacaoService`:**
    - `detalhe(Long estagioId, Authentication) -> AvaliacaoResponse`;
    - `listar(Authentication, EstadoAvaliacao estado, boolean pendentes, Pageable) -> Page<AvaliacaoResumoResponse(estagioId, estudante Ref, numeroEstudante, empresa Ref, estado, fichaSubmetida, relatorioEntregue, prazoRelatorio, notaFinal, resultado)>`:
      - só para o orientador (os seus) e a coordenação (a instituição); o ADMIN vê todas;
      - `pendentes=true` → não fechadas e com (ficha e relatório presentes) ou com o prazo do relatório passado.
  - **Rotas:**
    - `GET /api/estagios/{id}/avaliacao` (os 6 papéis);
    - `PUT …/avaliacao/classificacao` (ORIENTADOR);
    - `POST …/avaliacao/fechar` (ORIENTADOR);
    - `POST …/avaliacao/reabrir` (INSTITUICAO);
    - `GET /api/avaliacoes` (ORIENTADOR, INSTITUICAO, ADMIN).

- [ ] **Step 1: Write failing tests:**
  - `ClassificacaoServiceTest`: um teste por regra de fecho, pela ordem, mais:
    - `fechaComNotaEResultado` (A–G = 14, ficha 4,0 → 14,3 `APROVADO`);
    - `fechaSemFichaDepoisDoPrazo`;
    - `semRelatorioReprova`;
    - `horasInsuficientesReprovaComNota`;
    - `notaForaDosLimites422`;
    - `reabrirSoFechada`;
    - `reabertaFechaDeNovoRecalculaEHistorico`;
    - `fechadaNaoSeClassifica422`.
  - `ConsultaAvaliacaoServiceTest`:
    - `estudanteNaoVeNotaAntesDoFecho`;
    - `estudanteVeTudoDepoisDoFecho`;
    - `supervisorNuncaVeNota`;
    - `listaPendentesDoOrientador`.
- [ ] **Step 2:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o -q test -Dtest='ClassificacaoServiceTest,ConsultaAvaliacaoServiceTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `SPRING_DATASOURCE_URL=… ./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase5b): classificação, fecho, reabertura e consulta da avaliação`.

### Task 5: e2e da 5B e documentação

**Files:**
- Create: `scripts/e2e-fase5b.sh` (a partir de `e2e-fase5a.sh`; base `gestao_estagios_e2e_f5b`), `docs/api/avaliacoes.md`.
- Modify:
  - `docs/02`: D1–D3 e D10–D14, com as alternativas; e a criação no início (decisão do plano);
  - `docs/03`: V20 e o módulo `avaliacao/`;
  - `docs/04`: fluxo da avaliação, com diagrama;
  - `docs/05`: `app.avaliacao` e o limite de 10 MB;
  - `docs/06`;
  - `docs/07` e o histórico em `docs/README.md` (só as nossas linhas);
  - `docs/01`;
  - `docs/api/README.md`.

**Passos do e2e** (dias de trabalho = 7 dias, para não depender do dia da semana):
1. **Preparação:** contas, estágio preparado (`REMOTO`, 08:00–17:00) e iniciado. `GET …/avaliacao` → `EM_CURSO`; `PUT …/ficha` → 422 `"A avaliação só começa quando o estágio terminar."`
2. **Registos:** por SQL, o início recua 12 dias. Registo tardio de 10 dias passados, todos validados em lote (`horasValidadas` = 80 ≥ 80).
3. **Fim:** por SQL, `data_fim` = hoje − 1 → a tarefa automática conclui o estágio.
4. **Ficha:** `GET …/ficha` (supervisor) traz `sugestaoAssiduidade` e `prova`. Um `PUT` com 7 critérios + `submeter` → 422 com a lista; os 8 critérios + dados da empresa + `submeter` → 200, com o `resultado`. O estudante passa a ver a ficha (200).
5. **Relatório:** o estudante entrega o PDF (201); o supervisor tenta descarregar → 404.
6. **Classificação:** o orientador classifica A–F (sem G) e o parecer. `fechar` → 422 `"Faltam critérios por classificar: G."`; depois de completar G, `fechar` → 200 com `FECHADA`, `notaFinal` e `APROVADO`. O estudante vê a nota.
7. **Bloqueio do relatório:** o estudante tenta substituir o relatório → 422 (está a ser classificado ou fechado).
8. **Reabertura:** a coordenação reabre (200, `REABERTA`); o orientador muda A e fecha de novo; o histórico tem `FECHADA`, `REABERTA` e `FECHADA`.
9. **Segundo estudante sem relatório:** prazos passados por SQL (`data_fim` = hoje − 20), ficha submetida, `fechar` com `semRelatorio: true` → `REPROVADO`, `"Relatório não entregue."`
10. **Lista:** `GET /api/avaliacoes` pelo orientador → 2.

- [ ] **Step 1:** Write `scripts/e2e-fase5b.sh`.
- [ ] **Step 2:** Run `bash scripts/e2e-fase5b.sh`. Expected: `TODOS OS PASSOS OK`.
- [ ] **Step 3:** Run os e2e anteriores (fases 1–4, 5a, segurança). Expected: todos OK.
- [ ] **Step 4:** Write the docs.
- [ ] **Step 5:** Commit `test(fase5b): e2e da avaliação; docs`.
