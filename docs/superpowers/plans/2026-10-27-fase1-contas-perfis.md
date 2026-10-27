# Fase 1 — Contas e perfis: plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Contas para INSTITUICAO, ORIENTADOR e SUPERVISOR; perfil estruturado do estudante (curso, competências, idiomas, CV) com percentagem de completude; documentos do estudante (só PDF) validados pela coordenação.

**Architecture:** Uma migration nova (`V9`) e módulos novos ao lado dos existentes, com a mesma estrutura `controller/dto/entity/repository/service`. A criação de contas com senha temporária fica num único `ContaService`. Os ficheiros (CV e documentos) passam por `ArmazenamentoFicheiros`, que grava no disco e regista metadados na tabela `ficheiro`.

**Tech Stack:** Java 21, Spring Boot 4.1.1 (webmvc, data-jpa, security/oauth2 resource server, validation, flyway), PostgreSQL + pgvector, Lombok, JUnit 5 + Mockito + AssertJ.

**Spec:** `docs/superpowers/specs/2026-10-27-fase1-contas-perfis-design.md`

Abreviaturas: `<main>` = `src/main/java/com/insutec/gestao_estagios`, `<test>` = `src/test/java/com/insutec/gestao_estagios`.

## Global Constraints

- Não editar `V1`–`V8`. Todo o esquema novo vai em `src/main/resources/db/migration/V9__contas_e_perfis.sql`.
- Sem dependências Maven novas.
- Mensagens de erro e de API em português (padrão atual: "utilizador", "registar").
- Exceções: 404 `RecursoNaoEncontradoException`, 409 `RecursoDuplicadoException`, 422 `RegraNegocioException`, 403 `AcessoNegadoException`. Nunca `IllegalStateException`/`IllegalArgumentException` em serviços.
- O ID do utilizador autenticado é o `subject` do JWT (`Authentication.getName()`).
- Senha temporária: 12 caracteres do alfabeto `ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789` (`SecureRandom`). Conta criada com `alteracaoSenhaObrigatoria = true`.
- Email normalizado: `trim().toLowerCase(Locale.ROOT)`.
- Ficheiros: só PDF (`application/pdf` + conteúdo a começar por `%PDF-`), máximo 5 MB, em `${app.storage.dir}` (por omissão `./storage`, no `.gitignore`).
- Uma só instituição na prática: quando o autor é ADMIN usa-se a instituição com sigla `INSUTEC`.
- Testes unitários sem base de dados (Mockito). O teste de arranque e o script e2e usam o PostgreSQL local.

## Review Focus

1. Email com maiúsculas/espaços igual a uma conta existente ao criar orientador/supervisor/INSTITUICAO → 409, não uma segunda conta (Task 2).
2. Ficheiro com nome `.pdf` mas conteúdo que não é PDF, ou ficheiro vazio → 422 com mensagem clara (Task 8).
3. INSTITUICAO a repor a senha de um ADMIN/INSTITUICAO, ou EMPRESA a gerir um supervisor de outra empresa → 403 / 404 (Tasks 2 e 6).
4. Validação em lote com IDs repetidos, inexistentes ou já validados → ignorados com motivo, sem 500 nem validação dupla (Task 10).
5. Competências que só diferem em acentos/maiúsculas no mesmo pedido ("Comunicação" e "comunicacao") → 422 duplicado (Task 7).

---

### Task 1: Esquema V9 e entidades

**Files:**
- Create: `src/main/resources/db/migration/V9__contas_e_perfis.sql`
- Create: `<main>/cursos/entity/Curso.java`, `<main>/competencias/entity/Competencia.java`, `<main>/estudantes/entity/EstudanteCompetencia.java` (+ `EstudanteCompetenciaId`), `<main>/estudantes/entity/EstudanteIdioma.java` (+ `EstudanteIdiomaId`), `<main>/estudantes/entity/NivelIdioma.java`, `<main>/estudantes/entity/Disponibilidade.java`, `<main>/shared/armazenamento/Ficheiro.java`, `<main>/orientadores/entity/Orientador.java`, `<main>/supervisores/entity/Supervisor.java`, `<main>/documentos/entity/TipoDocumento.java`, `<main>/documentos/entity/DocumentoEstudante.java`, `<main>/documentos/entity/EstadoDocumento.java`, `OrigemValidacao.java`, `ResultadoVerificacaoAuto.java`
- Modify: `<main>/identity/entity/Usuario.java` (mapear `instituicao`), `<main>/estudantes/entity/Estudante.java` (colunas novas), `.gitignore` (`storage/`)

**Interfaces:**
- Produces: as entidades acima com os nomes de campos em camelCase das colunas da spec (secção 2). Enums: `Disponibilidade {PRESENCIAL, REMOTO, HIBRIDO}`, `NivelIdioma {BASICO, INTERMEDIO, AVANCADO, NATIVO}`, `EstadoDocumento {PENDENTE, VALIDADO, REJEITADO}`, `OrigemValidacao {MANUAL, AUTOMATICA}`, `ResultadoVerificacaoAuto {CONFORME, SUSPEITO, INCONCLUSIVO}`.
- `Estudante` ganha `curso` (ManyToOne LAZY), `anoCurricular` (Short), `resumo`, `localizacao`, `disponibilidade`, `linkedinUrl`, `githubUrl`, `cv` (ManyToOne `Ficheiro`), `competencias` (`@OneToMany(mappedBy="estudante", cascade=ALL, orphanRemoval=true) Set<EstudanteCompetencia>`), `idiomas` (idem `Set<EstudanteIdioma>`).
- `Usuario.instituicao`: `@ManyToOne(fetch = LAZY) @JoinColumn(name = "instituicao_id")`.
- `DocumentoEstudante.verificacaoAutoDetalhes`: `String` com `@JdbcTypeCode(SqlTypes.JSON)`.

- [ ] **Step 1:** Escrever `V9__contas_e_perfis.sql` exatamente com as tabelas, colunas, CHECKs e UNIQUEs da secção 2 da spec, mais `INSERT INTO papeis(nome, descricao) VALUES ('ORIENTADOR', 'Docente que orienta estágios')`. FKs para `usuario`/`estudante` com `ON DELETE CASCADE` nas tabelas de ligação (`estudante_competencia`, `estudante_idioma`, `orientador`, `supervisor`, `documento_estudante`) e `RESTRICT` nas restantes. Índices: `documento_estudante(estado, submetido_em)`, `supervisor(empresa_id)`, `curso(instituicao_id)`.
- [ ] **Step 2:** Criar e alterar as entidades. Usar `Instant` para timestamps, com `@PrePersist`/`@PreUpdate` como em `Empresa`.
- [ ] **Step 3: Verificar contra uma base limpa.** Criar `gestao_estagios_e2e`, arrancar o jar com `--spring.datasource.url=…/gestao_estagios_e2e --server.port=8099` e confirmar `Successfully applied 9 migrations` e `Started GestaoEstagiosApplication` (o `ddl-auto: validate` prova que as entidades batem com o SQL). Parar e apagar a base.
- [ ] **Step 4:** `./mvnw -o test` → os 11 testes atuais passam (o teste de arranque aplica a V9 na base de desenvolvimento).
- [ ] **Step 5: Commit** `feat(fase1): esquema V9 e entidades de perfis, documentos e contas`

### Task 2: Contas com senha temporária

**Files:**
- Create: `<main>/shared/seguranca/UsuarioAtual.java`, `<main>/shared/seguranca/GeradorSenhaTemporaria.java`, `<main>/identity/service/ContaService.java`, `<main>/identity/controller/UsuarioController.java`, `<main>/identity/dto/CriarContaRequest.java`, `ContaCriadaResponse.java`, `SenhaRepostaResponse.java`, `<main>/empresas/service/EmpresaAtual.java`
- Modify: `<main>/vagas/service/VagaService.java` (usar `EmpresaAtual`, remover `obterEmpresaAutenticada`), `<main>/identity/repository/UsuarioRepository.java`
- Delete: `<main>/identity/service/UsuarioService.java`, `<main>/identity/dto/PapelResponse.java`, `RegistrarUsuarioRequest.java`, `UsuarioResponse.java` (vazios ou sem uso)
- Test: `<test>/identity/service/ContaServiceTest.java`, `<test>/shared/seguranca/GeradorSenhaTemporariaTest.java`; ajustar `VagaServiceTest` para mockar `EmpresaAtual`

**Interfaces:**
- `UsuarioAtual` (`@Component`): `Long id(Authentication)` (subject não numérico → `AcessoNegadoException`); `Usuario usuario(Authentication)`; `static boolean temPapel(Authentication, String papel)` (verifica `ROLE_<papel>`).
- `GeradorSenhaTemporaria` (`@Component`): `String gerar()`.
- `ContaService`:
  - `record NovaConta(String nomeCompleto, String email, String papel, Instituicao instituicao)`
  - `record ContaCriada(Usuario usuario, String senhaTemporaria)`
  - `ContaCriada criarConta(NovaConta)` — email já existe → `RecursoDuplicadoException("Já existe uma conta associada a este email.")`.
  - `Instituicao instituicaoDoAutor(Authentication)` — utilizador INSTITUICAO → a sua instituição; ADMIN → `INSUTEC`.
  - `String reporSenha(Long alvoId, Authentication autor)` — regras da spec secção 1 para ADMIN e INSTITUICAO; senão `AcessoNegadoException`.
  - `String gerarNovaSenha(Usuario alvo)` — sem verificação de permissões; usado por `SupervisorService` depois das suas próprias verificações.
- `EmpresaAtual` (`@Component`): `Empresa obter(Authentication)` (o mesmo comportamento que o `VagaService` tem hoje).
- `ContaCriadaResponse(Long id, String nomeCompleto, String email, String papel, String senhaTemporaria)`; `SenhaRepostaResponse(Long usuarioId, String senhaTemporaria)`; `CriarContaRequest(@NotBlank @Size(max=150) nomeCompleto, @NotBlank @Email @Size(max=254) email)`.
- Endpoints: `POST /api/usuarios/instituicao` (ADMIN) → 201 `ContaCriadaResponse`; `POST /api/usuarios/{id}/repor-senha` (ADMIN, INSTITUICAO) → 200 `SenhaRepostaResponse`.

- [ ] **Step 1: Testes que falham.**
  - `GeradorSenhaTemporariaTest.geraDozeCaracteresDoAlfabetoPermitido` (repetir 200 vezes: tamanho 12, só caracteres do alfabeto) e `duasSenhasSeguidasSaoDiferentes`.
  - `ContaServiceTest.criarContaNormalizaEmailECodificaSenha`: `" Docente@INSUTEC.ao "` → usuário guardado com `docente@insutec.ao`, papel pedido, `alteracaoSenhaObrigatoria == true`, `passwordEncoder.encode(senhaTemporaria)` chamado, e `senhaTemporaria` devolvida com 12 caracteres.
  - `criarContaComEmailExistenteLancaDuplicado` (`existsByEmail("docente@insutec.ao")` → true, input `"DOCENTE@insutec.ao"`).
  - `adminRepoeSenhaDeEstudante`, `adminNaoRepoeSenhaDeOutroAdmin` → `AcessoNegadoException`, `instituicaoRepoeSenhaDeOrientadorDaSuaInstituicao`, `instituicaoNaoRepoeSenhaDeInstituicao` → `AcessoNegadoException`, `instituicaoNaoRepoeSenhaDeOutraInstituicao` → `AcessoNegadoException`, `alvoInexistenteLancaNaoEncontrado`.
  - Depois de repor: `alteracaoSenhaObrigatoria == true` e hash novo guardado.
- [ ] **Step 2:** `./mvnw -o -q test -Dtest='ContaServiceTest,GeradorSenhaTemporariaTest'` → FALHA de compilação.
- [ ] **Step 3:** Implementar as interfaces acima e mudar o `VagaService` para `EmpresaAtual`.
- [ ] **Step 4:** `./mvnw -o test` → todos passam.
- [ ] **Step 5: Commit** `feat(fase1): criação de contas com senha temporária e repor senha`

### Task 3: Cursos

**Files:**
- Create: `<main>/cursos/{repository/CursoRepository, service/CursoService, controller/CursoController, dto/CursoRequest, dto/CursoResponse}.java`
- Test: `<test>/cursos/service/CursoServiceTest.java`

**Interfaces:**
- Consumes: `ContaService.instituicaoDoAutor(Authentication)`.
- `CursoRequest(@NotBlank @Size(max=150) nome, @Size(max=20) sigla)`; `CursoResponse(Long id, String nome, String sigla, boolean ativo)`.
- `CursoService`: `CursoResponse criar(CursoRequest, Authentication)`, `CursoResponse atualizar(Long id, CursoRequest, Authentication)`, `CursoResponse definirAtivo(Long id, boolean ativo, Authentication)`, `List<CursoResponse> listar(Authentication)` (só ativos, ordem por nome), `Curso obterAtivo(Long cursoId, Long instituicaoId)` (inexistente/inativo/outra instituição → `RegraNegocioException("O curso indicado não existe ou está inativo.")`).
- Endpoints: os de cursos da spec secção 5.

- [ ] **Step 1: Testes que falham:** `criarCursoDuplicadoNaMesmaInstituicaoLancaDuplicado` (nome igual sem distinguir maiúsculas), `obterAtivoRejeitaCursoInativo`, `obterAtivoRejeitaCursoDeOutraInstituicao`, `listarDevolveSoAtivos`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): gestão de cursos`

### Task 4: Registo e edição de estudantes pela coordenação

**Files:**
- Modify: `<main>/estudantes/dto/ResgistroEstudanteRequest.java` (+ `Long cursoId`, `@Min(1) @Max(6) Short anoCurricular`, ambos opcionais), `AtualizarEstudanteRequest.java` (+ os mesmos dois), `EstudanteResponse.java` (+ `Long cursoId, String cursoNome, Short anoCurricular`), `<main>/estudantes/service/EstudanteService.java`, `<main>/estudantes/controller/EstudanteController.java`
- Create: `<main>/estudantes/dto/EstudanteRegistadoResponse.java`
- Test: `<test>/estudantes/service/EstudanteServiceTest.java`

**Interfaces:**
- Consumes: `ContaService.criarConta`, `ContaService.instituicaoDoAutor`, `CursoService.obterAtivo`.
- `EstudanteRegistadoResponse(Long id, String nomeCompleto, String email, String numeroEstudante, boolean contaAtiva, Long cursoId, String cursoNome, Short anoCurricular, String senhaTemporaria)`.
- `EstudanteService.registarEstudante(ResgistroEstudanteRequest, Authentication) -> EstudanteRegistadoResponse`; `atualizarEstudante(Long, AtualizarEstudanteRequest, Authentication) -> EstudanteResponse`.
- Endpoint novo: `PUT /api/estudantes/{id}` (INSTITUICAO, ADMIN).

- [ ] **Step 1: Testes que falham:** `registoUsaSenhaTemporariaENaoONumero` (verifica que `encode` nunca recebe o número de estudante e que a resposta traz `senhaTemporaria`), `registoComCursoInativoLancaRegraNegocio`, `registoSemCursoEhPermitido`, `atualizarMudaCursoEAno`, `atualizarComEmailDeOutraContaLancaDuplicado`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar (o registo passa a criar o `Usuario` via `ContaService.criarConta` com papel `ESTUDANTE`).
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): registo de estudantes com senha temporária, curso e ano`

### Task 5: Orientadores

**Files:**
- Create: `<main>/orientadores/{repository/OrientadorRepository, service/OrientadorService, controller/OrientadorController, dto/CriarOrientadorRequest, dto/OrientadorResponse}.java`
- Test: `<test>/orientadores/service/OrientadorServiceTest.java`

**Interfaces:**
- Consumes: `ContaService.criarConta` (papel `ORIENTADOR`), `ContaService.instituicaoDoAutor`.
- `CriarOrientadorRequest(@NotBlank @Size(max=150) nomeCompleto, @NotBlank @Email @Size(max=254) email, @Size(max=120) departamento)`; `OrientadorResponse(Long id, String nomeCompleto, String email, String departamento, boolean contaAtiva)`.
- `OrientadorService`: `ContaCriadaResponse criar(CriarOrientadorRequest, Authentication)`, `Page<OrientadorResponse> listar(String termo, Pageable, Authentication)` (só da instituição do autor; `termo` pesquisa nome ou email), `OrientadorResponse definirAtivo(Long id, boolean ativo, Authentication)`, `OrientadorResponse obterResumo(Long usuarioId)` (usado em `/api/me`).

- [ ] **Step 1: Testes que falham:** `criarOrientadorFicaNaInstituicaoDoAutor`, `desativarOrientadorDeOutraInstituicaoLancaNaoEncontrado`, `listarFiltraPorInstituicao`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): gestão de orientadores académicos`

### Task 6: Supervisores da empresa

**Files:**
- Create: `<main>/supervisores/{repository/SupervisorRepository, service/SupervisorService, controller/SupervisorController, dto/CriarSupervisorRequest, dto/SupervisorResponse}.java`
- Test: `<test>/supervisores/service/SupervisorServiceTest.java`

**Interfaces:**
- Consumes: `EmpresaAtual.obter`, `ContaService.criarConta` (papel `SUPERVISOR`, instituição `null`), `ContaService.gerarNovaSenha`.
- `CriarSupervisorRequest(nomeCompleto, email, @Size(max=120) cargo, @Size(max=30) telefone)`; `SupervisorResponse(Long id, String nomeCompleto, String email, String cargo, String telefone, boolean contaAtiva, Long empresaId, String nomeEmpresa)`.
- `SupervisorRepository.findByIdAndEmpresa_Id(Long, Long)`, `findByEmpresa_Id(Long, Pageable)`.
- `SupervisorService`: `ContaCriadaResponse criar(CriarSupervisorRequest, Authentication)`, `Page<SupervisorResponse> listar(Authentication, Pageable)`, `definirAtivo(Long id, boolean, Authentication)`, `SenhaRepostaResponse reporSenha(Long id, Authentication)`, `SupervisorResponse obterResumo(Long usuarioId)`.
- Controller `/api/empresas/me/supervisores` (EMPRESA). **Verificar** que o mapeamento `/api/empresas/me/...` não colide com `/api/empresas/{id}` (o `{id}` é `Long`; "me" daria 400). Se colidir, mudar para `/api/empresas/{id:\d+}` no `EmpresaController`.

- [ ] **Step 1: Testes que falham:** `criarSupervisorLigaAEmpresaDoAutor`, `gerirSupervisorDeOutraEmpresaLancaNaoEncontrado` (para `definirAtivo` e `reporSenha`), `reporSenhaExigeTrocaNoProximoLogin`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): supervisores geridos pela empresa`

### Task 7: Catálogo de competências e competências do estudante

**Files:**
- Create: `<main>/competencias/{NormalizadorCompetencia, repository/CompetenciaRepository, service/CompetenciaService, controller/CompetenciaController, dto/CompetenciaResponse}.java`, `<main>/estudantes/service/EstudanteCompetenciaService.java`, `<main>/estudantes/dto/CompetenciaNivelRequest.java`, `CompetenciaNivelResponse.java`, `<main>/estudantes/service/EstudanteAtual.java`
- Modify: `<main>/estudantes/controller/EstudanteController.java` (+ `PUT /api/estudantes/me/competencias`)
- Test: `<test>/competencias/NormalizadorCompetenciaTest.java`, `<test>/estudantes/service/EstudanteCompetenciaServiceTest.java`

**Interfaces:**
- `NormalizadorCompetencia`: `static String chave(String nome)` (trim, espaços → um, minúsculas, sem acentos via `Normalizer.Form.NFD` e remoção de `\p{M}`); `static String nomeVisivel(String nome)` (trim + espaços → um).
- `CompetenciaService`: `Competencia obterOuCriar(String nome)`; `List<CompetenciaResponse> pesquisar(String termo)` (máx. 20, ordem por nome; termo vazio → os primeiros 20).
- `CompetenciaResponse(Long id, String nome)`; `CompetenciaNivelRequest(@NotBlank @Size(max=80) nome, @NotNull @Min(1) @Max(5) Integer nivel)`; `CompetenciaNivelResponse(Long competenciaId, String nome, int nivel)`.
- `EstudanteAtual` (`@Component`): `Estudante obter(Authentication)` (o ID do estudante é o ID do utilizador por causa do `@MapsId`; sem estudante → `AcessoNegadoException`).
- `EstudanteCompetenciaService.substituir(Estudante, List<CompetenciaNivelRequest>) -> List<CompetenciaNivelResponse>` — mais de 30 → `RegraNegocioException("Pode indicar no máximo 30 competências.")`; chave repetida → `RegraNegocioException("A competência \"<nome>\" está repetida.")`.

- [ ] **Step 1: Testes que falham:**
  - `chave("  Spring   Boot ")` e `chave("spring boot")` → `"spring boot"`; `chave("Comunicação")` → `"comunicacao"`; `nomeVisivel("  Spring   Boot ")` → `"Spring Boot"`.
  - `substituirReutilizaCompetenciaExistente`, `substituirCriaCompetenciaNova`, `substituirRejeitaRepetidasQueSoDiferemEmAcentos` (`"Comunicação"` + `"comunicacao"`), `substituirRejeitaMaisDeTrinta`, `substituirComListaVaziaRemoveTodas`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar. Endpoint `GET /api/competencias?termo=` para qualquer utilizador autenticado.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): catálogo de competências e competências do estudante`

### Task 8: Armazenamento de ficheiros e CV

**Files:**
- Create: `<main>/shared/armazenamento/{ArmazenamentoFicheiros, ValidadorPdf, FicheiroRepository, FicheiroResponse, RespostaFicheiro}.java`, `<main>/estudantes/service/CvService.java`
- Modify: `application.yaml` (`app.storage.dir: ${STORAGE_DIR:./storage}`; `spring.servlet.multipart.max-file-size: 5MB`, `max-request-size: 6MB`), `.env.example` (`STORAGE_DIR=./storage`), `ErroApiHandler` (`MaxUploadSizeExceededException` → 413 `"O ficheiro excede o limite de 5 MB."`), `EstudanteController`
- Test: `<test>/shared/armazenamento/ValidadorPdfTest.java`, `ArmazenamentoFicheirosTest.java` (usa `@TempDir`), `<test>/estudantes/service/CvServiceTest.java`

**Interfaces:**
- `ValidadorPdf.validar(MultipartFile)`: vazio → `RegraNegocioException("O ficheiro está vazio.")`; tipo ≠ `application/pdf` ou primeiros 5 bytes ≠ `%PDF-` → `RegraNegocioException("Só são aceites ficheiros PDF.")`.
- `ArmazenamentoFicheiros` (`@Component`, recebe `@Value("${app.storage.dir}") Path raiz`):
  - `Ficheiro guardarPdf(MultipartFile, String pasta, Usuario dono)` — valida, grava em `<raiz>/<pasta>/<ano>/<uuid>.pdf`, calcula SHA-256 e guarda a entidade. Se a transação fizer rollback, apaga o ficheiro novo do disco (`TransactionSynchronization.afterCompletion` com `STATUS_ROLLED_BACK`).
  - `void apagar(Ficheiro)` — remove a entidade já; o ficheiro do disco só depois do commit.
  - `Resource ler(Ficheiro)`.
  - Caminhos sempre resolvidos e normalizados dentro de `raiz` (recusar `..`).
- `FicheiroResponse(Long id, String nomeOriginal, long tamanhoBytes, Instant criadoEm)`.
- `RespostaFicheiro.pdf(Ficheiro, Resource) -> ResponseEntity<Resource>` (`Content-Type: application/pdf`, `Content-Disposition: inline; filename*=UTF-8''<nome>`).
- `CvService`: `FicheiroResponse enviar(Authentication, MultipartFile)` (substitui e apaga o anterior), `ResponseEntity<Resource> descarregarMeu(Authentication)`, `void apagarMeu(Authentication)`, `ResponseEntity<Resource> descarregarDoEstudante(Long estudanteId)`; sem CV → `RecursoNaoEncontradoException("O estudante ainda não enviou o CV.")`.
- Endpoints de CV da spec secção 5.

- [ ] **Step 1: Testes que falham:**
  - `ValidadorPdfTest`: aceita `"%PDF-1.4\n…"` com tipo `application/pdf`; rejeita ficheiro vazio; rejeita conteúdo `"GIF89a"` com nome `cv.pdf` e tipo `application/pdf`; rejeita PDF verdadeiro com tipo `image/png`.
  - `ArmazenamentoFicheirosTest`: `guardarPdfGravaDentroDaRaizComHashCorreto` (comparar SHA-256 com `MessageDigest`); `pastaComPontoPontoEhRecusada`.
  - `CvServiceTest`: `enviarNovoCvApagaOAnterior`, `descarregarSemCvLancaNaoEncontrado`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): armazenamento de PDFs e CV do estudante`

### Task 9: Tipos de documento e envio pelo estudante

**Files:**
- Create: `<main>/documentos/{repository/TipoDocumentoRepository, repository/DocumentoEstudanteRepository, service/TipoDocumentoService, service/DocumentoEstudanteService, controller/TipoDocumentoController, controller/DocumentoEstudanteController, dto/TipoDocumentoRequest, dto/TipoDocumentoResponse, dto/DocumentoResponse, dto/DocumentoSituacaoResponse}.java`
- Test: `<test>/documentos/service/TipoDocumentoServiceTest.java`, `DocumentoEstudanteServiceTest.java`

**Interfaces:**
- Consumes: `ArmazenamentoFicheiros`, `EstudanteAtual`, `ContaService.instituicaoDoAutor`, `UsuarioAtual.temPapel`.
- `TipoDocumentoRequest(@NotBlank @Size(max=120) nome, @Size(max=500) descricao, @NotNull Boolean obrigatorio)`; `TipoDocumentoResponse(Long id, String nome, String descricao, boolean obrigatorio, boolean permiteValidacaoAutomatica, boolean ativo)`.
- `TipoDocumentoService`: `criar`, `atualizar`, `definirAtivo`, `List<TipoDocumentoResponse> listar(Authentication)` (ESTUDANTE → só ativos), `TipoDocumento obterAtivo(Long id)`. Nome duplicado na instituição → 409.
- `DocumentoResponse(Long id, Long tipoDocumentoId, String tipoNome, EstadoDocumento estado, String motivoRejeicao, Instant submetidoEm, Instant validadoEm, FicheiroResponse ficheiro)`.
- `DocumentoSituacaoResponse(Long tipoDocumentoId, String tipoNome, String descricao, boolean obrigatorio, DocumentoResponse documento)` (`documento` null se não foi enviado).
- `DocumentoEstudanteService`: `List<DocumentoSituacaoResponse> listarMeus(Authentication)`, `DocumentoResponse enviar(Authentication, Long tipoId, MultipartFile)`, `void apagar(Authentication, Long tipoId)`, `ResponseEntity<Resource> descarregarMeu(Authentication, Long tipoId)`, `List<DocumentoSituacaoResponse> listarDoEstudante(Long estudanteId)`.
- Documento `VALIDADO` → `enviar`/`apagar` lançam `RegraNegocioException("Este documento já foi validado e não pode ser alterado. Contacte a coordenação.")`.

- [ ] **Step 1: Testes que falham:** `enviarPrimeiraVezFicaPendente`, `reenviarRejeitadoVoltaAPendenteELimpaValidacao` (motivo, validador e data a null; ficheiro antigo apagado), `enviarSobreValidadoLancaRegraNegocio`, `apagarValidadoLancaRegraNegocio`, `enviarParaTipoInativoLancaRegraNegocio`, `listarMeusMostraTiposAtivosMesmoSemDocumento`, `estudanteSoVeTiposAtivos`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar. Endpoints de documentos do estudante e de tipos da spec secção 5.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): tipos de documento e envio de documentos pelo estudante`

### Task 10: Validação pela coordenação e situação documental

**Files:**
- Create: `<main>/documentos/service/ValidacaoDocumentoService.java`, `DocumentacaoService.java`, `<main>/documentos/controller/ValidacaoDocumentoController.java`, `<main>/documentos/dto/{DocumentoPendenteResponse, ValidarLoteRequest, ResultadoLoteResponse, RejeitarDocumentoRequest, SituacaoDocumental}.java`
- Test: `<test>/documentos/service/ValidacaoDocumentoServiceTest.java`, `DocumentacaoServiceTest.java`

**Interfaces:**
- `DocumentoPendenteResponse(Long id, Long estudanteId, String nomeEstudante, String numeroEstudante, Long tipoDocumentoId, String tipoNome, Instant submetidoEm)`.
- `ValidarLoteRequest(@NotEmpty @Size(max=100) List<@NotNull Long> ids)`; `ResultadoLoteResponse(int validados, List<Ignorado> ignorados)` com `record Ignorado(Long id, String motivo)`.
- `RejeitarDocumentoRequest(@NotBlank @Size(min=10, max=500) String motivo)`.
- `ValidacaoDocumentoService`: `Page<DocumentoPendenteResponse> pendentes(Long tipoId /*nullable*/, Pageable, Authentication)` (ordem `submetidoEm` ascendente, só da instituição do autor); `ResultadoLoteResponse validarLote(ValidarLoteRequest, Authentication)`; `DocumentoResponse rejeitar(Long id, RejeitarDocumentoRequest, Authentication)`; `ResponseEntity<Resource> descarregar(Long documentoId)`.
- Motivos de `Ignorado` (texto exato): `"Documento não encontrado."`, `"O documento já está validado."`, `"O documento está rejeitado."`. IDs repetidos são tratados uma vez só.
- `SituacaoDocumental(boolean podeCandidatar, boolean documentosValidados, List<String> obrigatoriosEmFalta, List<String> pendentes, List<String> rejeitados)` (listas com nomes de tipos).
- `DocumentacaoService.situacao(Long estudanteId) -> SituacaoDocumental` — regras da spec secção 4 (só tipos obrigatórios **ativos** contam; `pendentes`/`rejeitados` incluem também os opcionais).

- [ ] **Step 1: Testes que falham:**
  - `validarLoteComIdsMistos`: IDs `[1, 1, 2, 3, 99]` com 1 pendente, 2 validado, 3 rejeitado, 99 inexistente → `validados == 1`, três ignorados com os motivos exatos, documento 1 com `origemValidacao == MANUAL`, `validadoPor` e `validadoEm` preenchidos.
  - `rejeitarPendenteGuardaMotivo`, `rejeitarValidadoTambemEhPermitido` (é assim que a coordenação reabre um documento), `pendentesDeOutraInstituicaoNaoAparecem`.
  - `DocumentacaoServiceTest`: `semTiposObrigatoriosPodeCandidatarEEstaValidado`; `obrigatorioEmFaltaImpedeCandidatura`; `obrigatorioPendentePermiteCandidaturaMasNaoEstaValidado`; `obrigatorioRejeitadoImpedeCandidatura`; `todosObrigatoriosValidadosEstaValidado`; `tipoObrigatorioDesativadoDeixaDeContar`; `opcionalRejeitadoNaoImpedeCandidatura`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar. Endpoints de validação da spec secção 5 (INSTITUICAO, ADMIN; descarregar também ORIENTADOR).
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): validação de documentos pela coordenação e situação documental`

### Task 11: Perfil do estudante e completude

**Files:**
- Create: `<main>/estudantes/service/PerfilEstudanteService.java`, `CalculadoraCompletude.java`, `<main>/estudantes/dto/{AtualizarPerfilRequest, IdiomaRequest, IdiomaResponse, PerfilEstudanteResponse, CompletudeResponse, CursoResumo}.java`
- Modify: `EstudanteController` (`GET`/`PUT /api/estudantes/me/perfil`, `GET /api/estudantes/{id}/perfil`)
- Test: `<test>/estudantes/service/CalculadoraCompletudeTest.java`, `PerfilEstudanteServiceTest.java`

**Interfaces:**
- Consumes: `EstudanteAtual`, `DocumentacaoService.situacao`.
- `AtualizarPerfilRequest(@Size(max=5000) resumo, @Size(max=180) localizacao, Disponibilidade disponibilidade, @Size(max=255) linkedinUrl, @Size(max=255) githubUrl, @Size(max=10) List<@Valid IdiomaRequest> idiomas)`; `IdiomaRequest(@NotBlank @Size(max=60) idioma, @NotNull NivelIdioma nivel)`.
- `CompletudeResponse(int percentagem, List<String> emFalta)`.
- `CalculadoraCompletude.calcular(Estudante, SituacaoDocumental) -> CompletudeResponse`. Os rótulos de `emFalta`, por esta ordem e com este texto exato: `"Curso"`, `"Ano curricular"`, `"Resumo"`, `"Localização"`, `"Disponibilidade"`, `"Pelo menos 3 competências"`, `"Pelo menos 1 idioma"`, `"CV"`, `"Documentos obrigatórios"`. O item dos documentos conta como cumprido quando `obrigatoriosEmFalta` está vazio. Texto só com espaços conta como vazio.
- `PerfilEstudanteResponse(Long id, String nomeCompleto, String email, String numeroEstudante, CursoResumo curso, Short anoCurricular, String resumo, String localizacao, Disponibilidade disponibilidade, String linkedinUrl, String githubUrl, List<IdiomaResponse> idiomas, List<CompetenciaNivelResponse> competencias, FicheiroResponse cv, SituacaoDocumental documentacao, CompletudeResponse completude)`.
- `PerfilEstudanteService`: `obterMeu(Authentication)`, `atualizarMeu(Authentication, AtualizarPerfilRequest)`, `obterDoEstudante(Long id)`.
- Links que não comecem por `https://` → `RegraNegocioException("O link do LinkedIn deve começar por https://.")` (e equivalente para o GitHub). Idioma repetido (sem distinguir maiúsculas) → `RegraNegocioException("O idioma \"<idioma>\" está repetido.")`.

- [ ] **Step 1: Testes que falham:**
  - `CalculadoraCompletudeTest`: `perfilVazioDaZeroEListaTodosOsNove`; `perfilCompletoDaCem`; `cincoDeNoveArredondaPara56`; `duasCompetenciasNaoContam`; `resumoSoComEspacosNaoConta`; `semDocumentosObrigatoriosContaComoCumprido`.
  - `PerfilEstudanteServiceTest`: `atualizarSubstituiIdiomas`; `idiomaRepetidoLancaRegraNegocio` (`"Inglês"` + `"inglês"`); `linkSemHttpsLancaRegraNegocio`; `estudanteNaoAlteraCursoNemAno` (o pedido não tem esses campos, por isso basta confirmar que se mantêm).
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): perfil do estudante com percentagem de completude`

### Task 12: `/api/me`

**Files:**
- Create: `<main>/perfil/{MeController, MeService, dto/MeResponse, dto/InstituicaoResumo, dto/EmpresaResumo}.java`
- Test: `<test>/perfil/MeServiceTest.java`

**Interfaces:**
- Consumes: `UsuarioAtual.usuario`, `PerfilEstudanteService.obterDoEstudante`, `OrientadorService.obterResumo`, `SupervisorService.obterResumo`, `EmpresaRepository.findByUsuarioResponsavel_Id`.
- `MeResponse(Long id, String nomeCompleto, String email, Set<String> papeis, InstituicaoResumo instituicao, PerfilEstudanteResponse estudante, OrientadorResponse orientador, SupervisorResponse supervisor, EmpresaResumo empresa)`. Campos que não se aplicam ao papel ficam `null`. `InstituicaoResumo(Long id, String nome, String sigla)`; `EmpresaResumo(Long id, String nome, EstadoAprovacaoEmpresa estadoAprovacao)`. Um SUPERVISOR também recebe `empresa`.
- `GET /api/me` — qualquer utilizador autenticado.

- [ ] **Step 1: Testes que falham:** `estudanteRecebePerfilENaoEmpresa`, `empresaRecebeEmpresa`, `supervisorRecebeSupervisorEEmpresa`, `adminRecebeSoDadosBase`.
- [ ] **Step 2:** Correr → falha.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o test` → passa.
- [ ] **Step 5: Commit** `feat(fase1): endpoint /api/me`

### Task 13: Percurso completo (e2e)

**Files:**
- Create: `scripts/e2e-fase1.sh`

**Interfaces:**
- Consumes: todos os endpoints acima.
- O script lê o `.env` sem `source` (usar `grep`/`cut`, porque há valores com espaços), cria `gestao_estagios_e2e`, compila e arranca o jar na porta 8099 com `STORAGE_DIR` numa pasta temporária, corre o percurso, imprime `OK <passo>` / `FALHOU <passo>: <código> <corpo>` e, no fim (incluindo em erro, via `trap`), para a aplicação e apaga a base e a pasta. Sai com código ≠ 0 se algum passo falhar. Gera um PDF mínimo com `printf '%%PDF-1.4\n…%%%%EOF'`.

- [ ] **Step 1:** Escrever o script com os passos da spec secção 8, verificando em cada passo o código HTTP esperado e, nos pontos-chave, o corpo: `completude.percentagem == 100`, `documentacao.documentosValidados == true`, um PNG renomeado para `.pdf` → 422, um supervisor a ver os supervisores de outra empresa → 403 (não tem papel EMPRESA), a INSTITUICAO a repor a senha do ADMIN → 403.
- [ ] **Step 2:** `bash scripts/e2e-fase1.sh` → todos os passos `OK`, código de saída 0, e a base `gestao_estagios_e2e` já não existe no fim (`psql -l | grep e2e` vazio).
- [ ] **Step 3:** `./mvnw -o test` → todos passam.
- [ ] **Step 4: Commit** `test(fase1): script de percurso completo da Fase 1`
