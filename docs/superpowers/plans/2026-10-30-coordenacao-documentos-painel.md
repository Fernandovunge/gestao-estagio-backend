# Documentos institucionais, calendário e painel da coordenação — Plano (backend)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Declarações carregadas pela coordenação e confirmadas pelo estudante, validação configurável por tipo, calendário do ano letivo e resumo do painel da coordenação.

**Architecture:** Estende o módulo `documentos/` (tipo com `origem` e `exigeValidacao`, estados `POR_CONFIRMAR`/`CONTESTADO`, ocorrências) e acrescenta dois módulos: `anoletivo/` (ano letivo + etapas) e `painel/` (resumo com consultas agregadas). Migrações V17 (documentos) e V18 (ano letivo).

**Tech Stack:** Spring Boot 4, JPA, Flyway, PostgreSQL, JUnit 5 + Mockito + AssertJ (`./mvnw test`).

**Spec:** `docs/superpowers/specs/2026-10-30-coordenacao-documentos-painel-design.md`

## Global Constraints

- Trabalhar no ramo `fase3-coordenacao-documentos`; nunca no `main`. Não tocar em `EstudanteIdioma.java` nem nas alterações por fazer commit em `docs/07…` e `docs/README.md` (são do utilizador).
- Mensagens de erro exatamente como na spec (português de Portugal).
- Datas "hoje" em `Africa/Luanda`.
- Tipos existentes ficam `ESTUDANTE` + `exige_validacao = true` (comportamento atual inalterado).
- Carregamento em lote: até 200 ficheiros; cada um PDF até 5 MB (regras atuais do armazenamento).
- Acesso: rotas da coordenação `hasAnyRole('INSTITUICAO','ADMIN')`; do estudante `hasRole('ESTUDANTE')`.
- Toda a suite (`./mvnw test`) verde no fim de cada tarefa.

## Review Focus

1. **Estudante tenta mexer num documento institucional** (enviar, substituir, apagar por `POST/DELETE /me/documentos/{tipoId}`): 422 com a mensagem da spec — teste na Tarefa 2.
2. **Coordenação substitui um documento já `VALIDADO` ou `CONTESTADO`**: volta a `POR_CONFIRMAR`, limpa validação e mensagem, e a mensagem anterior fica nas ocorrências — teste na Tarefa 4.
3. **Nome do ficheiro no lote** com maiúsculas, espaços, `.PDF`, dois ficheiros para o mesmo estudante, número de outra instituição: associa / repetido / sem estudante corretamente, e `simular=true` não grava nada — teste na Tarefa 4.
4. **Etapas sobrepostas e fim do dia**: a 30 out (Luanda) a etapa atual é `CANDIDATURAS`, não `REGISTO_DOCUMENTACAO`; a 30 nov às 23h30 de Luanda ainda é `CANDIDATURAS` — teste na Tarefa 5.
5. **Obrigatório institucional `POR_CONFIRMAR`** não deixa candidatar e aparece em `porConfirmar`; um `ESTUDANTE` sem validação conta logo como validado para começar o estágio — teste na Tarefa 3.

---

### Task 1: Origem e validação no tipo de documento; estados novos (V17)

**Files:**
- Create: `src/main/resources/db/migration/V17__documentos_institucionais.sql`, `documentos/entity/OrigemDocumento.java`, `documentos/entity/DocumentoOcorrencia.java`, `documentos/entity/TipoOcorrencia.java`, `documentos/repository/DocumentoOcorrenciaRepository.java`
- Modify: `documentos/entity/TipoDocumento.java`, `EstadoDocumento.java`, `OrigemValidacao.java`, `DocumentoEstudante.java`, `dto/TipoDocumentoRequest.java`, `dto/TipoDocumentoResponse.java`, `service/TipoDocumentoService.java`
- Test: `TipoDocumentoServiceTest.java`

**Interfaces:**
- Produces: `enum OrigemDocumento { ESTUDANTE, INSTITUICAO }`; `TipoDocumento.origem` (default `ESTUDANTE`), `TipoDocumento.exigeValidacao` (default `true`); `EstadoDocumento` + `POR_CONFIRMAR`, `CONTESTADO`; `OrigemValidacao` + `DISPENSADA`, `ESTUDANTE`; `DocumentoEstudante.mensagemEstudante` (String ≤1000), `contestadoEm` (Instant); `DocumentoOcorrencia(documento, tipo: TipoOcorrencia {CARREGADO, CONFIRMADO, CONTESTADO, SUBSTITUIDO}, mensagem, autor: Usuario, ocorridoEm)`; `DocumentoOcorrenciaRepository.findByDocumento_IdOrderByOcorridoEmAsc(Long)`.
- `TipoDocumentoRequest` ganha `origem` (opcional, default `ESTUDANTE`) e `exigeValidacao` (opcional, default `true`); `TipoDocumentoResponse` devolve ambos. Para `INSTITUICAO` guarda-se `exigeValidacao=false`.

- [ ] **Step 1: Write the failing tests** em `TipoDocumentoServiceTest`: `criarSemOrigemFicaEstudanteComValidacao`, `criarInstitucionalGuardaExigeValidacaoFalse`, `mudarOrigemComDocumentosDa422` (mensagem `Não é possível mudar a origem de um tipo que já tem documentos.`), `mudarOrigemSemDocumentosPermite`.
- [ ] **Step 2: Run** `./mvnw test -Dtest=TipoDocumentoServiceTest` — Expected: FAIL (compilação: campos inexistentes).
- [ ] **Step 3: Implement.** V17: `ALTER TABLE tipo_documento ADD origem VARCHAR(20) NOT NULL DEFAULT 'ESTUDANTE' CHECK (origem IN ('ESTUDANTE','INSTITUICAO')), ADD exige_validacao BOOLEAN NOT NULL DEFAULT TRUE`; recriar `ck_documento_estudante_estado` com os 5 estados e `ck_documento_estudante_origem` com os 4 valores; `ADD mensagem_estudante VARCHAR(1000), ADD contestado_em TIMESTAMPTZ`; `CREATE TABLE documento_ocorrencia (id, documento_id FK ON DELETE CASCADE, tipo VARCHAR(20) CHECK, mensagem VARCHAR(1000), autor_usuario_id FK ON DELETE SET NULL, ocorrido_em TIMESTAMPTZ NOT NULL)` + índice por documento. Precisa de `DocumentoEstudanteRepository.existsByTipoDocumento_Id(Long)` para a regra da origem.
- [ ] **Step 4: Run** `./mvnw test -Dtest=TipoDocumentoServiceTest` e `bash scripts/verificar-esquema.sh` — Expected: PASS.
- [ ] **Step 5: Commit** `feat(fase3): origem e validação no tipo de documento`

### Task 2: Lado do estudante — sem validação, confirmar e relatar

**Files:**
- Modify: `service/DocumentoEstudanteService.java`, `controller/DocumentoEstudanteController.java`, `dto/DocumentoSituacaoResponse.java`, `dto/DocumentoResponse.java`
- Create: `dto/RelatarRequest.java`
- Test: `DocumentoEstudanteServiceTest.java`

**Interfaces:**
- Consumes: Task 1.
- Produces: `DocumentoEstudanteService.confirmar(Authentication, Long tipoId): DocumentoResponse`; `relatar(Authentication, Long tipoId, String mensagem): DocumentoResponse`; rotas `POST /api/estudantes/me/documentos/{tipoId}/confirmar` e `/relatar` (corpo `{mensagem}` 1–1000, `@NotBlank` "Descreva a inconsistência."). `DocumentoSituacaoResponse` + `origem`, `exigeValidacao`; `DocumentoResponse` + `mensagemEstudante`, `origemValidacao`.

- [ ] **Step 1: Write the failing tests:**
  - `enviarTipoSemValidacaoFicaValidadoDispensado` (estado `VALIDADO`, `origemValidacao=DISPENSADA`, `validadoEm` preenchido, sem validador);
  - `substituirTipoSemValidacaoJaValidadoPermite` e `apagarTipoSemValidacaoPermite`;
  - `substituirTipoSemValidacaoComEstagioDa422` (`Já tem um estágio; contacte a coordenação para alterar este documento.`, usa `EstagioRepository.existsByEstudante_IdAndEstadoNot(id, INTERROMPIDO)`);
  - `enviarTipoInstitucionalDa422`, `apagarTipoInstitucionalDa422` (`Este documento é emitido pelo INSUTEC e só a coordenação o pode alterar.`);
  - `confirmarPorConfirmarFicaValidadoPeloEstudante` (+ ocorrência `CONFIRMADO`);
  - `relatarPorConfirmarFicaContestadoComMensagem` (+ ocorrência `CONTESTADO` com a mensagem);
  - `confirmarForaDePorConfirmarDa422` e `relatarForaDePorConfirmarDa422` (`Este documento não está à espera da sua confirmação.`);
  - tipo `ESTUDANTE` com validação mantém o comportamento atual (teste existente continua verde).
- [ ] **Step 2: Run** `./mvnw test -Dtest=DocumentoEstudanteServiceTest` — Expected: FAIL.
- [ ] **Step 3: Implement.** `garantirQueNaoEstaValidado` só se aplica a tipos com `exigeValidacao=true`.
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** `feat(fase3): estudante confirma ou relata documentos do INSUTEC`

### Task 3: Situação documental com "por confirmar"

**Files:** Modify `dto/SituacaoDocumental.java`, `service/DocumentacaoService.java`, a mensagem de candidatura em `candidaturas/service/CandidaturaService.java`. Test: `DocumentacaoServiceTest.java`, `CandidaturaServiceTest` (só a mensagem).

**Interfaces:** `SituacaoDocumental(podeCandidatar, documentosValidados, obrigatoriosEmFalta, pendentes, rejeitados, porConfirmar)`; `porConfirmar` = nomes dos obrigatórios em `POR_CONFIRMAR` ou `CONTESTADO`.

- [ ] **Step 1: Write the failing tests:** `institucionalPorConfirmarNaoDeixaCandidatar`, `institucionalContestadoNaoDeixaCandidatarEFicaEmPorConfirmar`, `institucionalConfirmadoContaComoValidado`, `estudanteSemValidacaoContaParaComecarEstagio`; na candidatura, a mensagem inclui `por confirmar: Declaração com notas`.
- [ ] **Step 2: Run** `./mvnw test -Dtest='DocumentacaoServiceTest,CandidaturaServiceTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** (entregue = `PENDENTE` ou `VALIDADO`; em falta continua a ser "sem documento"; `POR_CONFIRMAR`/`CONTESTADO` contam como não entregues). Atualizar os sítios que constroem `SituacaoDocumental` (perfil do estudante devolve-a).
- [ ] **Step 4: Run** `./mvnw test` — Expected: PASS (toda a suite).
- [ ] **Step 5: Commit** `feat(fase3): situação documental com documentos por confirmar`

### Task 4: Coordenação — carregar (um e lote), em falta, contestados, ocorrências

**Files:**
- Create: `service/CarregamentoDocumentoService.java`, `controller/CarregamentoDocumentoController.java`, `dto/ResultadoCarregamentoResponse.java`, `dto/EstudanteSemDocumentoResponse.java`, `dto/DocumentoContestadoResponse.java`, `dto/OcorrenciaResponse.java`
- Modify: `service/ValidacaoDocumentoService.java` (fila só com `ESTUDANTE`+`exigeValidacao`), repositórios
- Test: `CarregamentoDocumentoServiceTest.java`, `ValidacaoDocumentoServiceTest.java`

**Interfaces:**
- `carregarUm(Authentication, Long estudanteId, Long tipoId, MultipartFile): DocumentoResponse` → `POST /api/estudantes/{id}/documentos/{tipoId}`.
- `carregarLote(Authentication, Long tipoId, List<MultipartFile>, boolean simular): ResultadoCarregamentoResponse` → `POST /api/tipos-documento/{tipoId}/carregamento?simular=` (multipart `ficheiros`).
- `ResultadoCarregamentoResponse(List<Associado> associados, List<String> semEstudante, List<String> repetidos, List<Invalido> invalidos)`; `Associado(ficheiro, estudanteId, nome, numero, substitui)`; `Invalido(ficheiro, motivo)`.
- `static String numeroDoFicheiro(String nomeOriginal)`: tira o caminho, a extensão `.pdf` (qualquer caixa) e os espaços; compara com `numeroEstudante` sem distinguir maiúsculas.
- `emFalta(Authentication, Long tipoId, Pageable): Page<EstudanteSemDocumentoResponse>` → `GET /api/tipos-documento/{tipoId}/em-falta`.
- `contestados(Authentication, Pageable): Page<DocumentoContestadoResponse>` (id, estudanteId, nome, numero, tipoId, tipoNome, mensagem, contestadoEm, ficheiroId) → `GET /api/documentos/contestados`.
- `ocorrencias(Authentication, Long documentoId): List<OcorrenciaResponse>` → `GET /api/documentos/{id}/ocorrencias`.

- [ ] **Step 1: Write the failing tests:**
  - `carregarUmCriaPorConfirmarComOcorrenciaCarregado`;
  - `carregarUmSubstituiValidadoOuContestadoVoltaAPorConfirmar` (limpa validação e mensagem; ocorrência `SUBSTITUIDO` guarda a mensagem anterior; apaga o ficheiro antigo);
  - `carregarTipoNaoInstitucionalDa422` (`Só se carregam documentos de tipos emitidos pelo INSUTEC.`);
  - `numeroDoFicheiro`: `"INF2026A01.pdf"→"INF2026A01"`, `" inf2026a01 .PDF"→"INF2026A01"`, `"pasta/INF2026A01.pdf"→"INF2026A01"`;
  - `loteAssociaRepetidosESemEstudante` (dois ficheiros do mesmo nº → ambos em `repetidos`; nº de outra instituição → `semEstudante`; já tem documento → `substitui=true`);
  - `loteSimularNaoGravaNada` (`documentoRepository.save` e `armazenamento.guardarPdf` nunca chamados);
  - `loteGravarUmInvalidoNaoImpedeOsOutros` (um ficheiro rejeitado pelo armazenamento vai para `invalidos` com o motivo);
  - `loteMaisDe200Da400` (`Pode carregar no máximo 200 ficheiros de cada vez.`);
  - `pendentesSoTiposQueExigemValidacao`.
- [ ] **Step 2: Run** `./mvnw test -Dtest='CarregamentoDocumentoServiceTest,ValidacaoDocumentoServiceTest'` — Expected: FAIL.
- [ ] **Step 3: Implement.** Gravação do lote: um `TransactionTemplate` por ficheiro. Limite de upload do multipart: confirmar que `spring.servlet.multipart.max-request-size` aceita 200×5 MB ou documentar o limite real em `docs/api/documentos.md` (se baixar o limite, ajustar a mensagem).
- [ ] **Step 4: Run** `./mvnw test` — Expected: PASS.
- [ ] **Step 5: Commit** `feat(fase3): coordenação carrega declarações, vê o que falta e as inconsistências`

### Task 5: Calendário do ano letivo (V18)

**Files:**
- Create: `anoletivo/entity/AnoLetivo.java`, `EtapaAnoLetivo.java`, `TipoEtapa.java`; `anoletivo/repository/*`; `anoletivo/dto/AnoLetivoRequest.java`, `AnoLetivoResponse.java`, `EtapaDto.java`; `anoletivo/service/AnoLetivoService.java`; `anoletivo/controller/AnoLetivoController.java`; `V18__ano_letivo.sql`
- Test: `anoletivo/service/AnoLetivoServiceTest.java`

**Interfaces:**
- `enum TipoEtapa { REGISTO_DOCUMENTACAO("Registo e documentação"), CANDIDATURAS("Candidaturas"), PREPARACAO("Preparação dos estágios"), ESTAGIOS("Estágios"), RELATORIOS_AVALIACAO("Relatórios e avaliação") }` com `nome()` legível.
- `AnoLetivoService.etapaAtual(AnoLetivo, LocalDate hoje): Optional<EtapaAnoLetivo>` — etapas que contêm `hoje`; havendo várias, a de `inicio` mais tarde.
- `atual(Long instituicaoId): Optional<AnoLetivo>`; `criar`, `atualizar`, `ativar` (desativa o anterior), `listar`.
- Rotas `GET /api/anos-letivos`, `GET /api/anos-letivos/atual` (404 `Não há um ano letivo ativo.`), `POST`, `PUT /{id}`, `PATCH /{id}/ativar`.

- [ ] **Step 1: Write the failing tests:** `etapaAtualComSobreposicaoEscolheAQueComecouDepois` (30 out 2026 → `CANDIDATURAS`); `etapaAtualNoUltimoDia` (30 nov → `CANDIDATURAS`; 1 dez → `PREPARACAO`); `semEtapaHojeDaVazio`; `criarSemUmaEtapaDa422` (`Falta a etapa "Estágios".`); `etapaForaDoAnoDa422`; `etapaComInicioDepoisDoFimDa422`; `designacaoRepetidaDa409`; `ativarDesativaOAnterior`.
- [ ] **Step 2: Run** `./mvnw test -Dtest=AnoLetivoServiceTest` — Expected: FAIL.
- [ ] **Step 3: Implement.** V18: `ano_letivo (id, instituicao_id FK, designacao VARCHAR(20), inicio DATE, fim DATE, ativo BOOLEAN, UNIQUE(instituicao_id, designacao))`, índice parcial único `WHERE ativo`; `etapa_ano_letivo (id, ano_letivo_id FK CASCADE, tipo VARCHAR(30) CHECK, inicio, fim, UNIQUE(ano_letivo_id, tipo))`. "Hoje" = `LocalDate.now(ZoneId.of("Africa/Luanda"))`, injetável por `Clock` (já usado na Fase 4).
- [ ] **Step 4: Run** `./mvnw test` + `bash scripts/verificar-esquema.sh` — Expected: PASS.
- [ ] **Step 5: Commit** `feat(fase3): calendário do ano letivo`

### Task 6: Resumo do painel da coordenação

**Files:** Create `painel/service/PainelCoordenacaoService.java`, `painel/controller/PainelController.java`, `painel/dto/PainelCoordenacaoResponse.java` (records aninhados). Modify repositórios com consultas agregadas. Test `painel/service/PainelCoordenacaoServiceTest.java`.

**Interfaces:** `GET /api/painel/coordenacao` → JSON exatamente como na spec 6. Consultas: contagem de candidaturas por estado (e por curso) com `submetidaEm` dentro do ano letivo; estudantes ativos por curso; "aptos" por curso calculado com uma consulta por curso sobre documentos (não por estudante); `declaracoesPorCarregar` por tipo institucional obrigatório; `cartasPorValidar`; `estagiosSemOrientador`; totais de cursos e empresas.

- [ ] **Step 1: Write the failing tests** (Mockito sobre os repositórios): `semAnoLetivoDevolveAnoLetivoNullEContaTudo`, `comAnoLetivoTrazEtapaAtualEDias` (30 out → `CANDIDATURAS`, `diasAteFimEtapa=31`), `pendentesSomamDeclaracoesPorCarregarDosTiposInstitucionaisObrigatorios`, `porCursoSoCursosAtivos`.
- [ ] **Step 2: Run** `./mvnw test -Dtest=PainelCoordenacaoServiceTest` — Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `./mvnw test` — Expected: PASS.
- [ ] **Step 5: Commit** `feat(fase3): resumo do painel da coordenação`

### Task 7: Empresa vê a origem; e2e; documentação

**Files:** Modify o DTO dos documentos do candidato (`candidaturas/dto/…DocumentoCandidato…`) com `origem`; Create `scripts/e2e-fase3a.sh`; Modify `docs/api/documentos.md`, `docs/api/candidaturas.md`; Create `docs/api/anos-letivos.md`, `docs/api/painel.md`; Modify `docs/02`, `03`, `04`. As notas desta fase em `docs/07` e `docs/README.md` (histórico) acrescentam-se mas **não entram no commit** — esses dois ficheiros já têm alterações do utilizador por fazer commit; ficam juntas, para o utilizador decidir.

- [ ] **Step 1:** teste de unidade da origem no DTO da empresa (FAIL → PASS).
- [ ] **Step 2:** `scripts/e2e-fase3a.sh` (base temporária, como os outros e2e): tipos com origem; ano letivo; lote com 3 PDFs (`A.pdf` sem estudante, dois associados, um repetido); estudante confirma um e contesta outro; coordenação substitui; estudante confirma; candidatura aceite; painel com os números esperados. Expected: `TUDO OK`.
- [ ] **Step 3:** `./mvnw test` verde; atualizar a documentação.
- [ ] **Step 4: Commit** `docs(fase3): documentos institucionais, ano letivo e painel; e2e`
