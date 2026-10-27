# Fase 2 — Candidaturas: plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Candidaturas a vagas com triagem, entrevista, oferta com prazo e confirmação pelo estudante, com retiradas/encerramentos automáticos, histórico e documentos visíveis para a empresa.

**Architecture:** Módulo novo `candidaturas/`. As transições de estado vivem na entidade (`Candidatura.mudarPara`), que valida a transição e acrescenta a linha de histórico (cascade). Os efeitos automáticos (retiradas, vaga preenchida/encerrada, expiração) ficam num só componente, `EncerramentoCandidaturas`, usado pelos serviços e pela tarefa agendada.

**Tech Stack:** Java 21, Spring Boot 4.1.1 (webmvc, data-jpa, security/oauth2, validation, flyway, scheduling), PostgreSQL, Lombok, JUnit 5 + Mockito + AssertJ.

**Spec:** `docs/superpowers/specs/2026-10-27-fase2-candidaturas-design.md`

Abreviaturas: `<main>` = `src/main/java/com/insutec/gestao_estagios`, `<test>` = `src/test/java/com/insutec/gestao_estagios`, `<cand>` = `<main>/candidaturas`.

## Global Constraints

- Esquema novo só em `src/main/resources/db/migration/V12__candidaturas.sql`. Não editar V1–V11.
- Sem dependências Maven novas.
- Mensagens em português, exatamente como na spec (secção 2).
- Exceções: 404 `RecursoNaoEncontradoException` (inclui "não é teu"), 409 `RecursoDuplicadoException`, 422 `RegraNegocioException`, 403 `AcessoNegadoException`.
- Fuso das datas de negócio: `ZoneId.of("Africa/Luanda")`.
- Configuração em `app.candidaturas`: `max-ativas: 5`, `prazo-resposta-padrao-dias: 5`, `prazo-resposta-maximo-dias: 30`, `expiracao-cron: "0 0 * * * *"`.
- Estados ativos: SUBMETIDA, EM_ENTREVISTA, APROVADA.
- Transição inválida → 422 `"Não é possível <ação> uma candidatura no estado <ESTADO>."`
- O estudante nunca recebe `observacoesInternas` nem a observação de linhas de histórico com origem `EMPRESA`.
- Reutilizar: `UsuarioAtual`, `EmpresaAtual`, `EstudanteAtual`, `ContaService.instituicaoDoAutor`, `DocumentacaoService.situacao`, `PerfilEstudanteService.obterDoEstudante`, `CvService.descarregarDoEstudante`, `ArmazenamentoFicheiros`, `RespostaFicheiro`.

## Review Focus

1. Dois estudantes a confirmar o último lugar ao mesmo tempo → só um fica CONFIRMADA (bloqueio da vaga + recontagem depois do bloqueio) — Task 5.
2. Estudante confirma depois do prazo, antes de a tarefa agendada correr → 422 e a candidatura fica EXPIRADA (gravada, não revertida pelo rollback) — Task 5.
3. Empresa aprova quando os lugares já estão todos ocupados por confirmados **e ofertas pendentes** → 422 — Task 4.
4. Candidaturas que terminaram (desistiu, retirada…) libertam lugar no limite de 5; quem tem CONFIRMADA não se candidata — Task 2.
5. Entrevista no passado, ONLINE com link `http://` ou sem link, PRESENCIAL sem local → 422 — Task 3.

---

### Task 1: Esquema V12, entidades e transições

**Files:**
- Create: `src/main/resources/db/migration/V12__candidaturas.sql`
- Create: `<cand>/entity/{Candidatura, Entrevista, HistoricoCandidatura, EstadoCandidatura, FormatoEntrevista, OrigemTransicao}.java`, `<cand>/CandidaturasProperties.java`
- Modify: `<main>/documentos/entity/TipoDocumento.java` (+ `visivelParaEmpresa`), `application.yaml` (bloco `app.candidaturas`)
- Test: `<test>/candidaturas/entity/CandidaturaTest.java`

**Interfaces:**
- Produces:
  - `enum EstadoCandidatura` com os 11 estados da spec; `boolean ativa()`; `boolean podeIrPara(EstadoCandidatura destino)` (tabela de transições da spec, secção 1).
  - `enum FormatoEntrevista {PRESENCIAL, ONLINE}`; `enum OrigemTransicao {ESTUDANTE, EMPRESA, SISTEMA}`.
  - `Candidatura`: `id, vaga (ManyToOne), estudante (ManyToOne), estado, mensagem, submetidaEm, atualizadaEm, prazoResposta (Instant), observacoesInternas, compatibilidade (BigDecimal), versao (@Version), entrevista (@OneToOne(mappedBy, cascade ALL, orphanRemoval)), historico (@OneToMany(mappedBy, cascade ALL) List, ordenado por ocorridoEm)`.
  - `static Candidatura nova(Vaga, Estudante, String mensagem, Usuario autor)`: estado SUBMETIDA e primeira linha de histórico (anterior null, origem ESTUDANTE).
  - `HistoricoCandidatura mudarPara(EstadoCandidatura destino, String acao, OrigemTransicao origem, Usuario autor, String observacao)`: transição inválida → `RegraNegocioException("Não é possível " + acao + " uma candidatura no estado " + estado + ".")`. Atualiza `estado` e `atualizadaEm`, acrescenta e devolve a linha.
  - `void registarNota(String observacao, OrigemTransicao, Usuario autor)`: linha de histórico com o mesmo estado (usada ao reagendar).
  - `Entrevista`: `candidatura (@OneToOne @MapsId), dataHora (Instant), formato, local, link, notas, atualizadaEm`.
  - `CandidaturasProperties` (`@ConfigurationProperties("app.candidaturas")`): `int maxAtivas = 5`, `int prazoRespostaPadraoDias = 5`, `int prazoRespostaMaximoDias = 30`, `String expiracaoCron`.
  - `TipoDocumento.visivelParaEmpresa` (Boolean, default false).

- [ ] **Step 1: Teste que falha** `CandidaturaTest`:
  - `novaFicaSubmetidaComHistorico`: estado SUBMETIDA; `historico` com 1 linha (anterior null, novo SUBMETIDA, origem ESTUDANTE).
  - `transicoesValidas` (parametrizado): SUBMETIDA→EM_ENTREVISTA, SUBMETIDA→NAO_SELECIONADA, SUBMETIDA→DESISTIU, SUBMETIDA→RETIRADA, SUBMETIDA→ENCERRADA, EM_ENTREVISTA→{APROVADA, REPROVADA, DESISTIU, RETIRADA, ENCERRADA}, APROVADA→{CONFIRMADA, RECUSADA, EXPIRADA, RETIRADA, ENCERRADA} passam e acrescentam histórico.
  - `transicoesInvalidasLancam422`: p.ex. SUBMETIDA→APROVADA, CONFIRMADA→DESISTIU, EXPIRADA→CONFIRMADA lançam `RegraNegocioException` com a mensagem `"Não é possível confirmar uma candidatura no estado EXPIRADA."` (para a última, `acao="confirmar"`).
  - `ativasSaoSoTres`: `ativa()` é true apenas para SUBMETIDA, EM_ENTREVISTA, APROVADA.
- [ ] **Step 2:** `./mvnw -o -q test -Dtest=CandidaturaTest` → falha de compilação.
- [ ] **Step 3:** Escrever a V12 exatamente como na secção 4 da spec (CHECK com os 11 estados, `uk_candidatura_vaga_estudante`, índice único parcial `uk_candidatura_confirmada_estudante ON candidatura(estudante_id) WHERE estado = 'CONFIRMADA'`, `ALTER TABLE tipo_documento ADD COLUMN visivel_para_empresa BOOLEAN NOT NULL DEFAULT FALSE`). Criar as entidades, enums e properties (`@EnableConfigurationProperties` ou `@Component`).
- [ ] **Step 4:** `./mvnw -o -q test -Dtest=CandidaturaTest` → passa; `bash scripts/verificar-esquema.sh` → `ESQUEMA OK` com 12 migrations.
- [ ] **Step 5: Commit** `feat(fase2): esquema V12, entidades de candidatura e transições`

### Task 2: Candidatar-se e listar as minhas

**Files:**
- Create: `<cand>/repository/CandidaturaRepository.java`, `<cand>/service/CandidaturaService.java`, `<cand>/service/CandidaturaMapper.java`, `<cand>/controller/CandidaturaController.java`, `<cand>/dto/{CandidatarRequest, CandidaturaResponse}.java`
- Modify: `<main>/vagas/repository/VagaRepository.java`
- Test: `<test>/candidaturas/service/CandidaturaServiceCandidatarTest.java`

**Interfaces:**
- Consumes: `EstudanteAtual.obter`, `DocumentacaoService.situacao`, `CandidaturasProperties`, `UsuarioAtual.usuario`.
- Produces:
  - `CandidaturaRepository`: `existsByVaga_IdAndEstudante_Id(Long, Long)`, `existsByEstudante_IdAndEstado(Long, EstadoCandidatura)`, `long countByEstudante_IdAndEstadoIn(Long, Collection<EstadoCandidatura>)`, `long countByVaga_IdAndEstadoIn(Long, Collection<EstadoCandidatura>)`, `List<Candidatura> findByEstudante_IdAndEstadoIn(Long, Collection<EstadoCandidatura>)`, `List<Candidatura> findByVaga_IdAndEstadoIn(Long, Collection<EstadoCandidatura>)`, `List<Candidatura> findByEstadoAndPrazoRespostaBefore(EstadoCandidatura, Instant)`, `Page<Candidatura> doEstudante(Long estudanteId, EstadoCandidatura estado /*null=todos*/, Pageable)` (@Query, ordem `submetidaEm desc`).
  - `VagaRepository.findByIdParaAtualizar(Long)` com `@Lock(LockModeType.PESSIMISTIC_WRITE)`.
  - `CandidatarRequest(@Size(max=2000) String mensagem)`.
  - `CandidaturaResponse(Long id, VagaResumo vaga, EstudanteResumo estudante, EstadoCandidatura estado, String mensagem, Instant submetidaEm, Instant atualizadaEm, Instant prazoResposta, EntrevistaResponse entrevista, String observacoesInternas, BigDecimal compatibilidade)` com records aninhados `VagaResumo(Long id, String titulo, Long empresaId, String nomeEmpresa)`, `EstudanteResumo(Long id, String nomeCompleto, String numeroEstudante, String cursoNome)`, `EntrevistaResponse(Instant dataHora, FormatoEntrevista formato, String local, String link, String notas)`.
  - `CandidaturaMapper` (`@Component`): `CandidaturaResponse paraEstudante(Candidatura)` (observações null), `CandidaturaResponse completa(Candidatura)`.
  - `CandidaturaService.candidatar(Long vagaId, CandidatarRequest, Authentication) -> CandidaturaResponse`.
  - Endpoints: `POST /api/vagas/{vagaId}/candidaturas` (ESTUDANTE, 201), `GET /api/candidaturas/minhas?estado=` (ESTUDANTE, paginado).

- [ ] **Step 1: Testes que falham** (`CandidaturaServiceCandidatarTest`, mensagens exatas da spec):
  - `candidataSeAVagaAberta` → estado SUBMETIDA, mensagem guardada sem espaços extra.
  - `vagaEmRascunhoOuForaDoPrazoLanca422` (`"A vaga não está aberta a candidaturas."`); `vagaComDataLimiteHojeEstaAberta`.
  - `quemJaConfirmouNaoSeCandidata` (`"Já confirmou um estágio e não pode candidatar-se a outras vagas."`).
  - `segundaCandidaturaAMesmaVagaDa409` (`"Já se candidatou a esta vaga."`).
  - `sextaCandidaturaAtivaLanca422` (`"Atingiu o limite de 5 candidaturas ativas."`) — o count é feito só com os 3 estados ativos (verificar o argumento passado ao repositório).
  - `documentacaoQueNaoPermiteLanca422` → mensagem começa por `"A sua documentação não permite candidatar-se: "` e inclui os nomes em falta/rejeitados.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar na ordem das regras da spec (secção 2, 1→5).
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase2): estudante candidata-se a vagas`

### Task 3: Entrevista, não selecionar e reprovar

**Files:**
- Create: `<cand>/service/SelecaoService.java`, `<cand>/service/AcessoCandidatura.java`, `<cand>/dto/{EntrevistaRequest, DecisaoRequest}.java`
- Modify: `CandidaturaController`
- Test: `<test>/candidaturas/service/SelecaoServiceEntrevistaTest.java`

**Interfaces:**
- Consumes: `EmpresaAtual.obter`, `UsuarioAtual`, `CandidaturaMapper.completa`.
- Produces:
  - `AcessoCandidatura` (`@Component`): `Candidatura daEmpresa(Long id, Authentication)` (404 `"Candidatura não encontrada."` se a vaga não é da empresa do autor), `Candidatura doEstudante(Long id, Authentication)` (idem para o dono), `Candidatura paraLeitura(Long id, Authentication)` (estudante dono, empresa da vaga, ou INSTITUICAO/ADMIN/ORIENTADOR da instituição do estudante; senão 404).
  - `EntrevistaRequest(@NotNull OffsetDateTime dataHora, @NotNull FormatoEntrevista formato, @Size(max=255) String local, @Size(max=500) String link, @Size(max=1000) String notas)`; `DecisaoRequest(@Size(max=2000) String observacoes)`.
  - `SelecaoService.marcarEntrevista(Long id, EntrevistaRequest, Authentication) -> CandidaturaResponse` (SUBMETIDA → EM_ENTREVISTA; EM_ENTREVISTA → reagenda com `registarNota("Entrevista reagendada.", EMPRESA, autor)`; outro estado → 422 com `acao="marcar a entrevista de"`).
  - `naoSelecionar(Long, DecisaoRequest, Authentication)`, `reprovar(Long, DecisaoRequest, Authentication)` → `CandidaturaResponse`; guardam `observacoesInternas`.
  - Endpoints: `PUT /api/candidaturas/{id}/entrevista`, `POST /{id}/nao-selecionar`, `POST /{id}/reprovar` (EMPRESA).

- [ ] **Step 1: Testes que falham:** `marcarEntrevistaPassaAEmEntrevista`; `reagendarMantemEstadoEAcrescentaHistorico` (última linha com observação `"Entrevista reagendada."`); `entrevistaNoPassadoLanca422` (`"A entrevista tem de ser marcada para uma data futura."`); `presencialSemLocalLanca422` (`"Indique o local da entrevista presencial."`); `onlineSemLinkOuComHttpLanca422` (`"Indique um link https:// para a entrevista online."`); `empresaDeOutraVagaRecebe404`; `naoSelecionarGuardaObservacoesInternas`; `reprovarDeSubmetidaLanca422`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase2): entrevista e decisões de triagem da empresa`

### Task 4: Aprovar com lugares e prazo

**Files:**
- Create: `<cand>/dto/AprovarRequest.java`
- Modify: `SelecaoService`, `CandidaturaController`
- Test: `<test>/candidaturas/service/SelecaoServiceAprovarTest.java`

**Interfaces:**
- Produces: `AprovarRequest(LocalDate prazoResposta, @Size(max=2000) String observacoes)`; `SelecaoService.aprovar(Long id, AprovarRequest, Authentication) -> CandidaturaResponse`; `POST /api/candidaturas/{id}/aprovar` (EMPRESA).
- Prazo guardado como `prazo.atTime(23, 59, 59).atZone(Africa/Luanda).toInstant()`; omitido = hoje + `prazoRespostaPadraoDias`.

- [ ] **Step 1: Testes que falham:** `aprovarSemPrazoUsaCincoDias` (prazo = fim do dia hoje+5 em Luanda); `aprovarComPrazoDaEmpresa`; `prazoNoPassadoOuAlemDeTrintaDiasLanca422` (`"O prazo de resposta deve estar entre hoje e 30 dias."`, testar hoje−1 e hoje+31; hoje e hoje+30 aceites); `semLugaresContandoOfertasPendentesLanca422` (numeroVagas=2, 1 CONFIRMADA + 1 APROVADA → `"Não há lugares disponíveis nesta vaga para mais ofertas."`); `aprovarDeSubmetidaLanca422`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar (contagem com `countByVaga_IdAndEstadoIn(vagaId, {CONFIRMADA, APROVADA})`).
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase2): aprovar candidatura com prazo de resposta`

### Task 5: Respostas do estudante e efeitos automáticos

**Files:**
- Create: `<cand>/service/EncerramentoCandidaturas.java`
- Modify: `CandidaturaService`, `CandidaturaController`
- Test: `<test>/candidaturas/service/CandidaturaServiceRespostasTest.java`, `<test>/candidaturas/service/EncerramentoCandidaturasTest.java`

**Interfaces:**
- Produces:
  - `EncerramentoCandidaturas`: `void retirarOutras(Candidatura confirmada)` (outras ativas do estudante → RETIRADA, origem SISTEMA, observação `"Retirada automaticamente: o estudante confirmou outro estágio."`); `void encerrarAtivasDaVaga(Long vagaId, String observacao)` (→ ENCERRADA); `boolean expirarSeVencida(Candidatura, Instant agora)`; `int expirarOfertasVencidas(Instant agora)` (com `@Transactional`).
  - `CandidaturaService.confirmar(Long id, Authentication)`, `recusar(...)`, `desistir(...)` → `CandidaturaResponse`. Endpoints `POST /api/candidaturas/{id}/confirmar|recusar|desistir` (ESTUDANTE).
- `confirmar`: bloquear a vaga com `findByIdParaAtualizar`; se `expirarSeVencida` → gravar a EXPIRADA numa transação própria (`REQUIRES_NEW` via `EncerramentoCandidaturas.expirarEmNovaTransacao(Long candidaturaId)`) e lançar 422 `"O prazo para responder a esta oferta terminou."`; senão CONFIRMADA → `retirarOutras` → se `countByVaga_IdAndEstadoIn(vagaId, {CONFIRMADA}) >= numeroVagas`: vaga ENCERRADA e `encerrarAtivasDaVaga(vagaId, "Encerrada automaticamente: a vaga foi preenchida.")`.

- [ ] **Step 1: Testes que falham:** `confirmarRetiraAsOutrasAtivas`; `confirmarUltimoLugarEncerraVagaECandidaturasRestantes`; `confirmarComLugaresLivresNaoEncerraVaga`; `confirmarDepoisDoPrazoExpiraELanca422` (verifica `expirarEmNovaTransacao` chamado); `confirmarBloqueiaAVaga` (verifica `findByIdParaAtualizar`); `recusarEDesistir`; `desistirDeAprovadaLanca422` (usa recusar); `estudanteDeOutraCandidaturaRecebe404`; `expirarOfertasVencidasSoAsAprovadasComPrazoPassado`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase2): confirmação, recusa, desistência e retiradas automáticas`

### Task 6: Expiração agendada e encerramento da vaga

**Files:**
- Create: `<cand>/service/ExpiracaoOfertasJob.java`, `<main>/config/AgendamentoConfig.java` (`@EnableScheduling`)
- Modify: `<main>/vagas/service/VagaService.java` (encerrarVaga chama `encerrarAtivasDaVaga(id, "Encerrada automaticamente: a vaga foi encerrada pela empresa.")`), `VagaServiceTest`
- Test: `<test>/candidaturas/service/ExpiracaoOfertasJobTest.java`

**Interfaces:**
- Produces: `ExpiracaoOfertasJob.executar()` com `@Scheduled(cron = "${app.candidaturas.expiracao-cron}", zone = "Africa/Luanda")` → chama `expirarOfertasVencidas(Instant.now())` e regista no log quantas expiraram.

- [ ] **Step 1: Testes que falham:** `jobChamaExpiracaoComAgora`; `VagaServiceTest.encerrarVagaEncerraCandidaturasAtivas`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa (o teste de arranque confirma o cron válido).
- [ ] **Step 5: Commit** `feat(fase2): expiração agendada de ofertas e encerramento com a vaga`

### Task 7: Consultas e visibilidade

**Files:**
- Create: `<cand>/service/ConsultaCandidaturaService.java`, `<cand>/dto/HistoricoResponse.java`
- Modify: `CandidaturaRepository` (listagens da empresa e da instituição), `CandidaturaController`, `<main>/estudantes/dto/PerfilEstudanteResponse.java` (+ `semDocumentacao()`)
- Test: `<test>/candidaturas/service/ConsultaCandidaturaServiceTest.java`

**Interfaces:**
- Produces:
  - `HistoricoResponse(EstadoCandidatura estadoAnterior, EstadoCandidatura estadoNovo, OrigemTransicao origem, String observacao, Instant ocorridoEm)`.
  - `CandidaturaRepository.daEmpresa(Long empresaId, Long vagaId, EstadoCandidatura estado, Pageable)`, `daInstituicao(Long instituicaoId, EstadoCandidatura estado, Long vagaId, Long estudanteId, Pageable)` (@Query, parâmetros null = sem filtro, ordem `atualizadaEm desc`).
  - `ConsultaCandidaturaService`: `minhas(EstadoCandidatura, Pageable, Authentication)`, `daEmpresa(Long vagaId, EstadoCandidatura, Pageable, Authentication)`, `daInstituicao(EstadoCandidatura, Long vagaId, Long estudanteId, Pageable, Authentication)`, `detalhe(Long, Authentication)`, `historico(Long, Authentication) -> List<HistoricoResponse>`, `candidato(Long, Authentication) -> PerfilEstudanteResponse`, `cvDoCandidato(Long, Authentication) -> ResponseEntity<Resource>`.
  - Endpoints da spec secção 5 (`/empresa`, `/{id}`, `/{id}/historico`, `GET /api/candidaturas`, `/{id}/candidato`, `/{id}/candidato/cv`).

- [ ] **Step 1: Testes que falham:** `estudanteNaoVeObservacoesInternas` (detalhe); `historicoParaEstudanteOmiteObservacoesDaEmpresa` (linha EMPRESA com observação → null; linha SISTEMA mantém); `empresaVeObservacoes`; `coordenacaoDeOutraInstituicaoRecebe404`; `candidatoVemSemDocumentacao` (`documentacao()` null); `empresaDeFora404NoCandidato`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase2): consultas de candidaturas com regras de visibilidade`

### Task 8: Documentos visíveis para a empresa

**Files:**
- Create: `<cand>/service/DocumentosCandidatoService.java`, `<cand>/dto/DocumentoVisivelResponse.java`
- Modify: `<main>/documentos/dto/{TipoDocumentoRequest, TipoDocumentoResponse}.java` (+ `Boolean visivelParaEmpresa`), `TipoDocumentoService` (null no PUT mantém; no POST = false), `TipoDocumentoServiceTest` e chamadas existentes do construtor, `CandidaturaController`
- Test: `<test>/candidaturas/service/DocumentosCandidatoServiceTest.java`, `TipoDocumentoServiceTest` (+ casos)

**Interfaces:**
- Produces: `DocumentoVisivelResponse(Long documentoId, String tipoNome, EstadoDocumento estado, Instant submetidoEm)`; `DocumentosCandidatoService.listar(Long candidaturaId, Authentication) -> List<DocumentoVisivelResponse>`, `descarregar(Long candidaturaId, Long documentoId, Authentication) -> ResponseEntity<Resource>`; endpoints `GET /api/candidaturas/{id}/candidato/documentos` e `/{documentoId}/ficheiro` (EMPRESA, via `AcessoCandidatura.daEmpresa`).

- [ ] **Step 1: Testes que falham:** `listaSoTiposAtivosEVisiveisNaoRejeitados` (visível+validado e visível+pendente aparecem; não visível, inativo e rejeitado não); `ficheiroDeDocumentoNaoVisivelDa404` (`"Documento não encontrado."`); `ficheiroDeDocumentoDeOutroEstudanteDa404`; `TipoDocumentoServiceTest.putSemVisivelMantemValor`, `postSemVisivelFicaFalse`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase2): empresa vê os documentos dos tipos marcados como visíveis`

### Task 9: Fila de documentos com prioridade, e2e e documentação

**Files:**
- Modify: `<main>/documentos/repository/DocumentoEstudanteRepository.java` (`fila`: ordenar primeiro os estudantes com candidatura APROVADA/CONFIRMADA)
- Create: `scripts/e2e-fase2.sh`
- Modify (docs): `docs/api/candidaturas.md` (nova), `docs/api/tipos-documento` (em `docs/api/documentos.md`), `docs/api/README.md`, `docs/03-arquitetura.md` (V12, módulo, tabelas), `docs/04-fluxos.md` (fluxo da candidatura), `docs/02-tecnologias-e-decisoes.md` (decisões A/A/5/prazo da empresa), `docs/07-estado-e-proximas-fases.md` (Fase 2 concluída), `docs/README.md` (histórico), `rotas.md`

**Interfaces:**
- Consumes: todos os endpoints acima. O script segue o padrão de `scripts/e2e-fase1.sh` (base `gestao_estagios_e2e`, porta 8099, `trap` de limpeza, `OK`/`FALHOU`, código de saída). Para a expiração altera `candidatura.prazo_resposta` com `psql` na base temporária.

- [ ] **Step 1:** Escrever `scripts/e2e-fase2.sh` com o percurso da spec secção 9, incluindo: fila de documentos com o estudante aprovado primeiro; empresa de fora → 404; estudante não recebe `observacoesInternas`.
- [ ] **Step 2:** `bash scripts/e2e-fase2.sh` → falha nos passos da fila (ordem ainda antiga).
- [ ] **Step 3:** Alterar a query `fila` (ordem: `case when exists(candidatura do estudante em APROVADA/CONFIRMADA) then 0 else 1 end`, depois `submetidoEm`, `id`).
- [ ] **Step 4:** `bash scripts/e2e-fase2.sh` → `TODOS OS PASSOS OK`; `bash scripts/e2e-fase1.sh` → `TODOS OS PASSOS OK`; `./mvnw -o test` → passa.
- [ ] **Step 5:** Atualizar a documentação listada e `rotas.md`.
- [ ] **Step 6: Commit** `feat(fase2): prioridade na fila de documentos, e2e e documentação`
