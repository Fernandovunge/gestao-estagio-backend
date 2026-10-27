# Fase 3 — Compatibilidade e recomendações (IA) — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Serviço Python de vetores + compatibilidade estudante↔vaga explicada (0–100 %), recomendações ao estudante e ordenação dos candidatos para a empresa.

**Architecture:** O Python (FastAPI, sem estado) transforma texto em vetores e PDF em texto. O Spring guarda os vetores em pgvector (`vetor_ia`), processa-os em segundo plano e compõe a pontuação numa classe pura (`CalculadoraCompatibilidade`). Os pedidos dos utilizadores nunca chamam o Python.

**Tech Stack:** Python 3.12, FastAPI, sentence-transformers, pypdf, pytest · Spring Boot 4.1.1, Java 21, JdbcTemplate + pgvector, RestClient, JUnit 5 + Mockito + AssertJ.

**Spec:** `docs/superpowers/specs/2026-10-27-fase3-compatibilidade-ia-design.md`

## Global Constraints

- Python em `~/Projetos/Python_projects/Gestao-estagios/gestao-estagios-ia/`, repositório git próprio, venv `~/Projetos/Python_projects/.venv` (já ativo).
- Modelo `paraphrase-multilingual-MiniLM-L12-v2`, dimensão **384**, vetores normalizados.
- Cabeçalho `X-Chave-Servico`; falta/errada → 401 `{"detail": "Chave de serviço inválida."}`; `/v1/saude` sem chave.
- Python escuta só `127.0.0.1:8001`.
- Spring: migration `V13__compatibilidade_ia.sql`; Maven sempre `./mvnw -o` (sem internet; não há `hibernate-vector` → coluna `vetor` só por `JdbcTemplate` com `?::vector`).
- Reescala semântica 0,30 → 0 %, 0,85 → 100 %. Pesos 50/30/10/10. Tudo em `app.ia` (spec §3).
- `app.ia.chave` vazia = IA desligada (a tarefa não faz nada; `servico: DESLIGADO`).
- Fuso `Africa/Luanda` para "hoje".
- Mensagens de erro em português, como nas fases anteriores; 404 para o que o utilizador não pode ver.
- Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Nunca adicionar `.env` nem `src/main/java/.../estudantes/entity/EstudanteIdioma.java` (alteração do utilizador).
- Trabalho no backend na branch `fase3-compatibilidade-ia`.

## Decisões do plano (refinam a spec)

- **Sem entidade JPA para `vetor_ia`:** toda a tabela é lida/escrita por `RepositorioVetores` (JdbcTemplate). Evita mapear metade da tabela e não muda nada visível.
- **Total exato:** `CompatibilidadeResponse` leva `@JsonIgnore Double valorExato`; é esse que se grava em `candidatura.compatibilidade` (2 casas).
- **Todas as componentes não avaliadas** → `estado CALCULADA`, `compatibilidade null`.
- **Gravação da compatibilidade** com JPQL `update Candidatura c set c.compatibilidade = :v where c.id = :id` (um bulk update não incrementa `@Version`), mais `@DynamicUpdate` na entidade.

## Review Focus

1. Python desligado a meio de um lote → nenhuma linha perde tentativas; perfil continua gravável; recomendações `A_CALCULAR`.
2. Estudante que muda de CV ou remove o CV → texto do CV antigo deixa de entrar no vetor.
3. Empresa vê só compatibilidade das próprias candidaturas (404 noutras), estudante só das suas.
4. Ordenação `ordenar=compatibilidade` com nulos no fim e paginação estável.
5. Vetores de um modelo diferente nunca se misturam com os atuais.

---

## Parte A — serviço Python (repositório `gestao-estagios-ia`)

### Task 1: Esqueleto, configuração, chave e `/v1/saude`

**Files:**
- Create: `../gestao-estagios-ia/{requirements.txt,.gitignore,.env.example,pytest.ini}`
- Create: `../gestao-estagios-ia/app/{__init__.py,config.py,seguranca.py,modelo.py,main.py}`
- Test: `../gestao-estagios-ia/tests/{conftest.py,test_saude_seguranca.py}`

**Interfaces:**
- Produces: `config.Definicoes(chave_servico: str, modelo: str, dispositivo: str)` e `config.carregar() -> Definicoes` (lê env; `.env` opcional via leitura simples; falta de `IA_CHAVE_SERVICO` → `RuntimeError("IA_CHAVE_SERVICO não definida.")`).
- Produces: `modelo.Codificador` (Protocol) com `nome: str`, `dimensao: int`, `dispositivo: str`, `codificar(textos: list[str]) -> list[list[float]]`.
- Produces: `main.criar_app(definicoes: Definicoes, codificador: Codificador) -> FastAPI`; `main.app` criado no import com `carregar()` e `modelo.CodificadorSentenceTransformers` (carregamento preguiçoso no evento de arranque).
- Produces: `tests/conftest.py` com `CodificadorFalso` (dimensão 384, vetor determinístico por hash do texto, normalizado) e fixture `cliente` (`TestClient(criar_app(Definicoes("teste-chave", "falso", "cpu"), CodificadorFalso()))`), e `CABECALHO = {"X-Chave-Servico": "teste-chave"}`.

- [ ] **Step 1:** `git init` em `../gestao-estagios-ia`; instalar dependências no venv: `pip install pypdf python-multipart pytest` e escrever `requirements.txt` com as versões instaladas (`pip freeze | grep -iE '^(fastapi|uvicorn|sentence-transformers|torch|transformers|pypdf|python-multipart|pytest|httpx|numpy)=='`). `.gitignore`: `.env`, `__pycache__/`, `.pytest_cache/`. `pytest.ini`: `markers = lento: usa o modelo verdadeiro`.
- [ ] **Step 2: Testes que falham** (`tests/test_saude_seguranca.py`):
  - `test_saude_sem_chave` → 200, `{"estado":"ok","modelo":"falso","dimensao":384,"dispositivo":"cpu"}`.
  - `test_vetores_sem_chave_401` e `test_vetores_chave_errada_401` → 401, `detail == "Chave de serviço inválida."`.
  - `test_carregar_sem_chave_falha` (monkeypatch remove env) → `RuntimeError`.
- [ ] **Step 3:** `pytest -q` → FAIL (módulo não existe).
- [ ] **Step 4:** Implementar. `seguranca.verificar_chave` é uma dependência FastAPI que compara com `secrets.compare_digest`. `CodificadorSentenceTransformers(nome, dispositivo)` escolhe `cuda` se `dispositivo == "auto"` e `torch.cuda.is_available()`. A rota `/v1/vetores` pode já existir com corpo mínimo (Task 2 completa).
- [ ] **Step 5:** `pytest -q` → PASS.
- [ ] **Step 6: Commit** `feat: esqueleto do serviço de IA com chave e saúde`.

### Task 2: `POST /v1/vetores` com blocos

**Files:**
- Modify: `app/modelo.py`, `app/main.py`
- Test: `tests/test_vetores.py`, `tests/test_modelo_real.py`

**Interfaces:**
- Produces: `modelo.partir_em_blocos(ids: list[int], tamanho: int = 128, sobreposicao: int = 16) -> list[list[int]]` (função pura sobre ids de *tokens*).
- Produces: resposta `{"modelo": str, "dimensao": int, "vetores": list[list[float]]}`.

- [ ] **Step 1: Testes que falham** (`test_vetores.py`, com `CodificadorFalso`):
  - `test_devolve_um_vetor_por_texto_na_ordem` (2 textos → 2 vetores, iguais a `CodificadorFalso.codificar` de cada um).
  - `test_vetores_normalizados` (norma ≈ 1 ± 1e-5).
  - `test_lista_vazia_422`, `test_mais_de_64_textos_422`, `test_texto_vazio_422` (`"   "`), `test_texto_maior_que_50000_422`.
  - `test_partir_em_blocos`: 300 ids → blocos `[0:128]`, `[112:240]`, `[224:300]`; 50 ids → 1 bloco.
- [ ] **Step 2:** `pytest -q tests/test_vetores.py` → FAIL.
- [ ] **Step 3:** Implementar: pedido Pydantic `textos: list[str]` com `min_length=1, max_length=64` e validação de cada texto (`strip()` não vazio, ≤ 50 000). `CodificadorSentenceTransformers.codificar`: para cada texto, `tokenizer(texto, add_special_tokens=False)["input_ids"]`, `partir_em_blocos(..., tamanho=modelo.max_seq_length - 2)`, `tokenizer.decode` de cada bloco, `model.encode(blocos, normalize_embeddings=True)`, média, renormalizar.
- [ ] **Step 4: Teste lento** (`test_modelo_real.py`, `@pytest.mark.lento`): com o modelo verdadeiro, `cos("programador Java", "desenvolvedor de software") > cos("programador Java", "enfermeira")`; um texto de 600 palavras produz 384 números com norma ≈ 1.
- [ ] **Step 5:** `pytest -q` e `pytest -q -m lento` → PASS.
- [ ] **Step 6: Commit** `feat: vetores com blocos para textos longos`.

### Task 3: `POST /v1/cv/texto` e README

**Files:**
- Create: `app/cv.py`, `README.md`
- Modify: `app/main.py`
- Test: `tests/pdfs.py` (gerador), `tests/test_cv.py`

**Interfaces:**
- Produces: `cv.extrair(dados: bytes) -> ResultadoCv(texto: str, paginas: int, legivel: bool)`; lança `PdfInvalido` (→ 422 `"Não foi possível ler o PDF."`).
- Produces: `tests/pdfs.pdf_com_texto(linhas: list[str]) -> bytes` (PDF mínimo escrito à mão: catálogo, página, fonte Helvetica, *stream* `BT … Tj … ET`, tabela xref correta) e `pdf_sem_texto() -> bytes` (página vazia).

- [ ] **Step 1: Testes que falham:**
  - `test_pdf_com_texto_legivel` (texto ≥ 100 caracteres não-espaço → `legivel True`, `paginas 1`, contém as palavras).
  - `test_pdf_sem_texto` → `legivel False`, `texto ""`.
  - `test_bytes_invalidos_422`, `test_pdf_cifrado_422` (cifrar com `pypdf.PdfWriter.encrypt`).
  - `test_maior_que_5mb_413`.
  - `test_espacos_normalizados` (`"a   b\n\n c"` → `"a b c"`).
  - `test_cv_sem_chave_401`.
- [ ] **Step 2:** `pytest -q tests/test_cv.py` → FAIL.
- [ ] **Step 3:** Implementar com `pypdf.PdfReader(io.BytesIO(dados))`; `reader.is_encrypted` → `PdfInvalido`; qualquer exceção do pypdf → `PdfInvalido`; `" ".join(texto.split())[:50000]`; legível se `len(texto.replace(" ", "")) >= 100`, senão texto `""`. Tamanho verificado antes de ler (> 5 × 1024 × 1024 → 413 `"O ficheiro excede 5 MB."`).
- [ ] **Step 4:** README: requisitos, `.env` (`IA_CHAVE_SERVICO`, `IA_MODELO`, `IA_DISPOSITIVO`), arranque `uvicorn app.main:app --host 127.0.0.1 --port 8001`, rotas com exemplos `curl`, `pytest -q` / `pytest -m lento`.
- [ ] **Step 5:** `pytest -q` → PASS (todos); arranque manual com `IA_CHAVE_SERVICO=x uvicorn …` e `curl 127.0.0.1:8001/v1/saude` → `dimensao 384`.
- [ ] **Step 6: Commit** `feat: extração do texto do CV e README`.

---

## Parte B — Spring (branch `fase3-compatibilidade-ia`)

### Task 4: Migration V13, entidades e configuração

**Files:**
- Create: `src/main/resources/db/migration/V13__compatibilidade_ia.sql` (SQL da spec §2; confirmar nomes contra V1–V12)
- Create: `vagas/entity/VagaCompetencia.java` (padrão de `EstudanteCompetencia`: `@EmbeddedId Id(vagaId, competenciaId)`, `obrigatoria`, `nivelMinimo`)
- Modify: `vagas/entity/Vaga.java` (`@OneToMany(mappedBy="vaga", cascade=ALL, orphanRemoval=true) Set<VagaCompetencia> competencias`; `@ManyToMany @JoinTable(name="vaga_curso_alvo") Set<Curso> cursosAlvo`)
- Modify: `estudantes/entity/Estudante.java` (`aceitaDeslocar` boolean = false, `cvTexto`, `cvTextoLegivel`, `@ManyToOne(LAZY) cvTextoFicheiro`)
- Modify: `candidaturas/entity/Candidatura.java` (`@DynamicUpdate`)
- Create: `ia/IaProperties.java`; Modify: `application.yaml` (bloco `app.ia` da spec §3), `.env.example` (`IA_URL`, `IA_CHAVE_SERVICO`)
- Test: `ia/IaPropertiesTest.java`

**Interfaces:**
- Produces: `IaProperties` (`@ConfigurationProperties("app.ia")`): `url, chave, modelo, timeoutSegundos, intervaloMs, lote, maxTentativas, candidatosRecomendacao, semelhancaMinima, semelhancaMaxima, Pesos pesos (semantica, competencias, academico, preferencias: int), List<String> localizacaoIgnorar`; `boolean ligada()` = chave não vazia.
- Produces: getters/setters Lombok novos em `Vaga`, `Estudante`, `VagaCompetencia(Vaga, Competencia, boolean obrigatoria, short nivelMinimo)`.

- [ ] **Step 1:** `git switch -c fase3-compatibilidade-ia`.
- [ ] **Step 2: Teste que falha:** `IaPropertiesTest.ligadaSoComChave` (`""`/`"  "`/`null` → false; `"x"` → true) e `valoresPorOmissao` (`lote 20`, `maxTentativas 5`, pesos 50/30/10/10, `semelhancaMinima 0.30`).
- [ ] **Step 3:** `./mvnw -o -q test -Dtest=IaPropertiesTest` → FAIL.
- [ ] **Step 4:** Implementar ficheiros acima.
- [ ] **Step 5:** `./mvnw -o -q test -Dtest=IaPropertiesTest` → PASS; `scripts/verificar-esquema.sh` → `ESQUEMA OK` (inclui `V13`).
- [ ] **Step 6: Commit** `feat(fase3): esquema da compatibilidade e configuração da IA`.

### Task 5: `CalculadoraCompatibilidade`

**Files:**
- Create: `ia/compatibilidade/{CalculadoraCompatibilidade,DadosCompatibilidade,CompetenciaPedida,Leitor,ComparadorLocalizacao}.java`
- Create: `ia/compatibilidade/dto/{CompatibilidadeResponse,ComponenteResponse,DetalheCompetencias,GrupoCompetencias,AbaixoDoNivel,EstadoCompatibilidade,ChaveComponente}.java`
- Test: `ia/compatibilidade/{CalculadoraCompatibilidadeTest,ComparadorLocalizacaoTest}.java`

**Interfaces:**
- Consumes: `IaProperties` (pesos, reescala, `localizacaoIgnorar`), `NormalizadorCompetencia.chave`.
- Produces:
  - `record CompetenciaPedida(Long competenciaId, String nome, boolean obrigatoria, int nivelMinimo)`.
  - `record DadosCompatibilidade(Double semelhanca, Double semelhancaCursoArea, List<CompetenciaPedida> pedidas, Map<Long,Short> niveisEstudante, Long cursoId, String cursoNome, Set<Long> cursosAlvo, String areaFormacao, Disponibilidade disponibilidade, String modalidadeVaga, String localizacaoEstudante, String localizacaoVaga, boolean aceitaDeslocar)` — `semelhanca == null` = estudante `SEM_TEXTO`; `semelhancaCursoArea == null` = vetores de curso/área não prontos.
  - `enum Leitor { ESTUDANTE, EMPRESA }`, `enum EstadoCompatibilidade { CALCULADA, A_CALCULAR }`, `enum ChaveComponente { SEMANTICA, COMPETENCIAS, ACADEMICO, PREFERENCIAS }`.
  - `record CompatibilidadeResponse(EstadoCompatibilidade estado, Integer compatibilidade, List<ComponenteResponse> componentes, Instant calculadoEm, @JsonIgnore Double valorExato)` + `static aCalcular()` (null, `List.of()`, null, null).
  - `record ComponenteResponse(ChaveComponente chave, String nome, int peso, boolean avaliado, Integer percentagem, String explicacao, @JsonInclude(NON_NULL) DetalheCompetencias detalhe)`.
  - `record DetalheCompetencias(GrupoCompetencias obrigatorias, GrupoCompetencias desejaveis, List<AbaixoDoNivel> abaixoDoNivel)`, `record GrupoCompetencias(int total, List<String> possui, List<String> faltam)`, `record AbaixoDoNivel(String nome, int nivelPedido, int nivelEstudante)`.
  - `@Component CalculadoraCompatibilidade(IaProperties)`: `CompatibilidadeResponse calcular(DadosCompatibilidade d, Leitor leitor)`; `int reescalar(double cosseno)` (público, usado no Task 8 também não — só interno; deixar package-private para testes).
  - `ComparadorLocalizacao(List<String> ignorar)`: `boolean coincidem(String a, String b)`.

- [ ] **Step 1: Testes que falham** — cada linha um `@Test` com o valor exato da spec §5 (nomes de componentes: "Semelhança semântica", "Competências", "Alinhamento académico", "Preferências de trabalho"):
  - Semântica: `cos 0.30 → 0`, `0.85 → 100`, `0.575 → 50`, `0.95 → 100` (clamp), `0.10 → 0`; explicação ESTUDANTE `≥75` → `"O teu perfil e a descrição da vaga são muito semelhantes."`, EMPRESA → `"O perfil do estudante e a descrição da vaga são muito semelhantes."`; `semelhanca null` → `avaliado false`, `"Perfil sem dados suficientes para comparar."`.
  - Competências: 5 obrigatórias (tem 4 no nível, falta Docker) → `percentagem 80`, explicação `"Possui 4 de 5 competências obrigatórias. Falta: Docker."`; obrigatória abaixo do nível conta 1 de 2 pontos e aparece em `abaixoDoNivel` com `(nome, nivelPedido, nivelEstudante)`; 1 obrig. (tem) + 2 desejáveis (tem 1) → pontos 3/4 → `75`, explicação termina em `" Desejáveis: 1 de 2."`; vaga sem competências → `avaliado false`, `"A vaga não indica competências."`.
  - Académico: sem curso → `avaliado true`, `0`, `"Curso não indicado no perfil."`; curso nos alvo → `100`, `"O curso Engenharia Informática está entre os cursos indicados pela empresa."`; fora dos alvo com `semelhancaCursoArea 0.85` → `100`, `"Curso Engenharia Informática comparado com a área Informática: 100%."`; `semelhancaCursoArea null` → `avaliado false`, `"A comparar o curso com a área da vaga."`.
  - Preferências: iguais + mesma cidade → 100; `HIBRIDO` vs `REMOTO` → modalidade 50; `PRESENCIAL` vs `REMOTO` → 0, com `aceitaDeslocar` → 50; vaga `REMOTO` → localização 100 mesmo sem localização do estudante; cidades diferentes → 0, com `aceitaDeslocar` → 50; disponibilidade nula + localização nula (vaga presencial) → `avaliado false`; explicação contém `"aceita"` quando `aceitaDeslocar` contou.
  - Total: pesos 50/30/10/10 com 88/80/100/75 → `85` e `valorExato 85.5` (50·88+30·80+10·100+10·75 = 8550 / 100); competências não avaliada → redistribui: 50/10/10 com 88/100/75 → `round(6150/70) = 88`; todas não avaliadas → `compatibilidade null`, `estado CALCULADA`.
  - `ComparadorLocalizacaoTest`: `"Luanda"` vs `"Patrice Lumumba, Luanda, Angola"` → true; `"Benguela, Angola"` vs `"Luanda, Angola"` → false (angola ignorado); acentos/maiúsculas (`"Huíla"` vs `"HUILA"`) → true; null → false.
- [ ] **Step 2:** `./mvnw -o -q test -Dtest='CalculadoraCompatibilidadeTest,ComparadorLocalizacaoTest'` → FAIL (não compila).
- [ ] **Step 3:** Implementar. Explicação das preferências: `"<Modalidade da vaga> em <localização da vaga>; <preferes|o estudante prefere> <disponibilidade><, mas aceitas deslocar-te|, mas aceita deslocar-se>."` (partes em falta omitidas). Explicação semântica: 2.ª/3.ª pessoa conforme `Leitor`, adjetivos da tabela da spec.
- [ ] **Step 4:** Mesmos testes → PASS.
- [ ] **Step 5: Commit** `feat(fase3): cálculo da compatibilidade por componentes`.

### Task 6: `RepositorioVetores`, `MarcadorVetores` e composição dos textos

**Files:**
- Create: `ia/vetores/{TipoVetor,EstadoVetor,LinhaVetor,RepositorioVetores,MarcadorVetores,ComposicaoTextos}.java`
- Test: `ia/vetores/{ComposicaoTextosTest,MarcadorVetoresTest}.java`

**Interfaces:**
- Produces:
  - `enum TipoVetor { ESTUDANTE, VAGA, VAGA_AREA, CURSO }`, `enum EstadoVetor { PENDENTE, ATUALIZADO, SEM_TEXTO, ERRO }`.
  - `record LinhaVetor(TipoVetor tipo, long entidadeId, EstadoVetor estado, String modelo, String hashTexto, int tentativas, boolean temVetor)`.
  - `@Repository RepositorioVetores(JdbcTemplate)`:
    - `void marcarPendente(TipoVetor, long id)` — `INSERT … ON CONFLICT (tipo, entidade_id) DO UPDATE SET estado='PENDENTE', tentativas=0, proxima_tentativa_em=NULL, atualizado_em=now()`.
    - `int marcarTodosPendentes()` — upsert de todos os `estudante.usuario_id`, `vaga.id` (VAGA e VAGA_AREA), `curso.id`; devolve linhas afetadas.
    - `List<LinhaVetor> reservarPendentes(int limite)` — `estado='PENDENTE' AND (proxima_tentativa_em IS NULL OR proxima_tentativa_em <= now()) ORDER BY atualizado_em LIMIT ? FOR UPDATE SKIP LOCKED`.
    - `void gravarVetor(TipoVetor, long id, float[] vetor, String modelo, String hash)` (texto `[a,b,…]` + `?::vector`, estado ATUALIZADO, tentativas 0, ultimo_erro NULL).
    - `void marcarAtualizado(TipoVetor, long id)`, `void marcarSemTexto(TipoVetor, long id, String hash)` (vetor NULL).
    - `void registarFalha(TipoVetor, long id, int tentativas, Instant proxima, EstadoVetor estado, String erro)`.
    - `Optional<EstadoVetor> estado(TipoVetor, long id)`; `Map<EstadoVetor, Long> contagens()`.
    - `OptionalDouble semelhanca(TipoVetor a, long idA, TipoVetor b, long idB)` — `1 - (x.vetor <=> y.vetor)` só se ambos `ATUALIZADO`.
    - `Map<Long, Double> semelhancasEstudanteVagas(long estudanteId, Collection<Long> vagaIds)`.
    - `List<Long> vagasAbertasMaisProximas(long estudanteId, LocalDate hoje, int limite)` e `List<Long> vagasAbertasRecentes(long estudanteId, LocalDate hoje, int limite)` — filtro "aberta" da Fase 2 (vaga `PUBLICADA`, empresa conta ativa e `APROVADA`, `data_limite_candidatura >= hoje`) + `NOT EXISTS` candidatura do estudante; a primeira junta `vetor_ia` VAGA `ATUALIZADO` e ordena por `<=>` ao vetor do estudante; a segunda ordena por `data_publicacao DESC`. Confirmar nomes das colunas de `empresa` em V6/V9.
  - `@Component MarcadorVetores(RepositorioVetores)`: `estudante(long)`, `vaga(long)` (VAGA + VAGA_AREA), `curso(long)`.
  - `@Component ComposicaoTextos`: `String estudante(Estudante)`, `String vaga(Vaga)`, `String area(Vaga)`, `String curso(Curso)`, `static String hash(String)` (SHA-256 hex minúsculo). Linhas separadas por `\n`; competências ordenadas por nome.

- [ ] **Step 1: Testes que falham:**
  - `ComposicaoTextosTest`: estudante com curso "Engenharia Informática", resumo, Java(4)/SQL(3), Inglês B2, CV legível → texto exato
    `"Engenharia Informática\n<resumo>\nCompetências: Java (nível 4), SQL (nível 3)\nIdiomas: Inglês (B2)\n<cvTexto>"`; CV `cvTextoLegivel false` → sem a linha do CV; estudante vazio → `""`; vaga → `"<titulo>\n<descricao>\n<requisitos>\nÁrea: <area>\nCompetências: Docker, Java"`; `hash("abc")` = `ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad`.
  - `MarcadorVetoresTest` (mock do repositório): `vaga(7)` chama `marcarPendente(VAGA,7)` e `marcarPendente(VAGA_AREA,7)`.
- [ ] **Step 2:** `./mvnw -o -q test -Dtest='ComposicaoTextosTest,MarcadorVetoresTest'` → FAIL.
- [ ] **Step 3:** Implementar. As consultas SQL do repositório são verificadas no e2e (Task 12); não há base em testes unitários.
- [ ] **Step 4:** Mesmos testes → PASS.
- [ ] **Step 5: Commit** `feat(fase3): repositório de vetores e composição dos textos`.

### Task 7: Competências e cursos-alvo da vaga, `aceitaDeslocar` e marcações

**Files:**
- Create: `vagas/service/VagaRequisitosService.java`, `vagas/dto/{SubstituirVagaCompetenciasRequest,VagaCompetenciaRequest,VagaCompetenciaResponse,SubstituirCursosAlvoRequest}.java`
- Modify: `vagas/controller/VagaController.java` (2 rotas PUT, `@PreAuthorize("hasRole('EMPRESA')")`), `vagas/dto/VagaResponse.java` (+ `List<VagaCompetenciaResponse> competencias, List<CursoResumo> cursosAlvo`), `vagas/service/VagaService.java` (preencher campos; tornar `converterParaResposta` público como `paraResposta(Vaga)`; `registarVaga` marca)
- Modify: `estudantes/dto/AtualizarPerfilRequest.java` (+ `Boolean aceitaDeslocar`), `estudantes/dto/PerfilEstudanteResponse.java` (+ `boolean aceitaDeslocar`), `PerfilEstudanteService` (grava `Boolean.TRUE.equals(...)`, marca), `EstudanteCompetenciaService.substituir` (marca), `CvService.enviar/apagarMeu` (marca), `EstudanteService.registarEstudante/atualizarEstudante` (marca), `CursoService.criar/atualizar` (marca curso)
- Test: `vagas/service/VagaRequisitosServiceTest.java`; atualizar construtores nos testes existentes; novos casos em `PerfilEstudanteServiceTest`, `CvServiceTest`, `CursoServiceTest`.

**Interfaces:**
- Consumes: `MarcadorVetores` (Task 6), `EmpresaAtual.obter`, `CompetenciaRepository.findAllById`, `CursoRepository.findAllById`.
- Produces: `VagaRequisitosService.substituirCompetencias(Long vagaId, SubstituirVagaCompetenciasRequest, Authentication) -> List<VagaCompetenciaResponse>`, `substituirCursosAlvo(Long vagaId, SubstituirCursosAlvoRequest, Authentication) -> List<CursoResumo>`; `VagaCompetenciaResponse(Long competenciaId, String nome, boolean obrigatoria, int nivelMinimo)`; `VagaService.paraResposta(Vaga) -> VagaResponse`.

- [ ] **Step 1: Testes que falham** (`VagaRequisitosServiceTest`):
  - vaga de outra empresa → `RecursoNaoEncontradoException`.
  - vaga `ENCERRADA` → `RegraNegocioException("Não é possível alterar uma vaga encerrada.")`.
  - competência inexistente id 99 → `"Competência 99 não existe."`; repetida → `"Competência repetida: Java."`.
  - mais de 30 → erro de validação (`@Size(max = 30, message = "Pode indicar no máximo 30 competências.")`) — testar com `Validator`.
  - `nivelMinimo` 0 ou 6 → validação (`@Min(1) @Max(5)`, mensagem `"O nível mínimo deve estar entre 1 e 5."`).
  - substituição mantém no sítio a que já existia (mesmo objeto, nível mudado) e chama `marcadorVetores.vaga(id)`.
  - cursos-alvo: curso inativo ou inexistente → `"Curso <id> não existe ou está inativo."`; lista vazia apaga; marca a vaga.
  - `PerfilEstudanteServiceTest.gravaAceitaDeslocarEMarcaVetor`; `CvServiceTest.enviarMarcaVetor`, `apagarMarcaVetor`; `CursoServiceTest.criarMarcaVetor`.
- [ ] **Step 2:** `./mvnw -o -q test -Dtest='VagaRequisitosServiceTest,PerfilEstudanteServiceTest,CvServiceTest,CursoServiceTest'` → FAIL.
- [ ] **Step 3:** Implementar. Rotas `PUT /api/vagas/{id}/competencias` e `PUT /api/vagas/{id}/cursos-alvo` com `@Valid`.
- [ ] **Step 4:** `./mvnw -o -q test` → PASS (suite completa; construtores atualizados).
- [ ] **Step 5: Commit** `feat(fase3): competências e cursos-alvo da vaga, aceita deslocar-se`.

### Task 8: `ServicoCompatibilidade`

**Files:**
- Create: `ia/compatibilidade/ServicoCompatibilidade.java`
- Modify: `candidaturas/repository/CandidaturaRepository.java` (+ `@Modifying @Query("update Candidatura c set c.compatibilidade = :valor where c.id = :id") int gravarCompatibilidade(Long id, BigDecimal valor)`)
- Test: `ia/compatibilidade/ServicoCompatibilidadeTest.java`

**Interfaces:**
- Consumes: `RepositorioVetores.estado/semelhanca/semelhancasEstudanteVagas`, `CalculadoraCompatibilidade.calcular`, `CandidaturaRepository.findByEstudante_IdAndEstadoIn / findByVaga_IdAndEstadoIn`.
- Produces (`@Service`, métodos `@Transactional` onde escrevem):
  - `CompatibilidadeResponse calcular(Estudante, Vaga, Leitor)` — estado ESTUDANTE não em {ATUALIZADO, SEM_TEXTO} ou VAGA não ATUALIZADO → `aCalcular()`; senão monta `DadosCompatibilidade` (semelhança `null` se estudante SEM_TEXTO; `semelhancaCursoArea` de CURSO↔VAGA_AREA).
  - `Map<Long, CompatibilidadeResponse> calcularParaVagas(Estudante, List<Vaga>, Leitor)` — uma consulta de semelhanças para todas.
  - `void atualizarCandidaturasDoEstudante(long estudanteId)`, `void atualizarCandidaturasDaVaga(long vagaId)` — para cada candidatura `ATIVOS`, calcula (Leitor.EMPRESA) e `gravarCompatibilidade(id, valor)` com `valorExato` arredondado a 2 casas (`HALF_UP`) ou `null` se `A_CALCULAR`.
  - `static BigDecimal valorParaGravar(CompatibilidadeResponse)`.

- [ ] **Step 1: Testes que falham** (mocks de repositórios, calculadora real com `IaProperties` por omissão):
  - vetor do estudante `PENDENTE` → `A_CALCULAR`; vetor da vaga ausente → `A_CALCULAR`.
  - estudante `SEM_TEXTO` + vaga `ATUALIZADO` → `CALCULADA` com SEMANTICA `avaliado false`.
  - os dados passados à calculadora incluem `niveisEstudante` das competências e os ids dos cursos-alvo (verificar resultado: curso nos alvo → ACADEMICO 100).
  - `atualizarCandidaturasDaVaga` grava `85.50` para `valorExato 85.5` e `null` quando `A_CALCULAR`.
- [ ] **Step 2:** `./mvnw -o -q test -Dtest=ServicoCompatibilidadeTest` → FAIL.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** Mesmo teste → PASS.
- [ ] **Step 5: Commit** `feat(fase3): serviço de compatibilidade e gravação nas candidaturas`.

### Task 9: `ClienteIa` e `ProcessadorVetores` (tarefa periódica)

**Files:**
- Create: `ia/cliente/{ClienteIa,RespostaVetores,RespostaCv,RespostaSaude,IaIndisponivelException,IaPedidoRejeitadoException}.java`
- Create: `ia/vetores/{ProcessadorVetores,ProcessadorVetoresJob}.java`
- Modify: `estudantes/repository/EstudanteRepository` (se for preciso `findAllById` com competências/idiomas — usar o existente), `shared/armazenamento/ArmazenamentoFicheiros.ler` (consumir)
- Test: `ia/vetores/ProcessadorVetoresTest.java`, `ia/cliente/ClienteIaTest.java`

**Interfaces:**
- Consumes: `IaProperties`, `RepositorioVetores`, `ComposicaoTextos`, `ServicoCompatibilidade.atualizarCandidaturasDo*`, `ArmazenamentoFicheiros.ler`.
- Produces:
  - `ClienteIa(IaProperties, RestClient.Builder)`: `RespostaVetores vetores(List<String> textos)`, `RespostaCv textoCv(byte[] pdf, String nomeFicheiro)`, `Optional<RespostaSaude> saude()` (timeout 2 s; qualquer falha → empty). Ligação recusada/timeout/5xx → `IaIndisponivelException`; 4xx → `IaPedidoRejeitadoException(int status, String detalhe)`. Envia `X-Chave-Servico`.
  - `record RespostaVetores(String modelo, int dimensao, List<float[]> vetores)`, `record RespostaCv(String texto, int paginas, boolean legivel)`, `record RespostaSaude(String estado, String modelo, int dimensao, String dispositivo)`.
  - `ProcessadorVetores.processarLote() -> int` (`@Transactional`; linhas tratadas). Algoritmo da spec §3 passos 2–6:
    - CV: `ESTUDANTE` com `cv != null` e `cvTextoFicheiro != cv` → `textoCv`; 422 → `cvTexto null`, `cvTextoLegivel false`, `cvTextoFicheiro = cv`; sem CV → limpa os três campos.
    - Linha cuja entidade já não existe → apagar a linha (`RepositorioVetores.apagar(tipo,id)` — acrescentar ao repositório).
    - `hash` igual + `modelo` igual a `app.ia.modelo` + `temVetor` → `marcarAtualizado`; texto vazio → `marcarSemTexto`.
    - Resposta com `dimensao != 384` ou `modelo != app.ia.modelo` → `IllegalStateException` (rollback, `log.error`, nada gravado).
    - `IaIndisponivelException` propaga (rollback, tentativas intactas).
    - `IaPedidoRejeitadoException` no lote de vetores → para cada linha do pedido: `tentativas+1`, `proxima = agora + min(10 s × 2^tentativas, 10 min)`, estado `ERRO` se `tentativas >= maxTentativas`, senão `PENDENTE`.
    - No fim, `atualizarCandidaturasDoEstudante`/`DaVaga` para cada ESTUDANTE/VAGA tratado (inclui "sem alterações" e SEM_TEXTO).
  - `ProcessadorVetoresJob`: `@Scheduled(fixedDelayString = "${app.ia.intervalo-ms:10000}")`; sai se `!propriedades.ligada()`; apanha `IaIndisponivelException` e regista `log.warn("Serviço de IA indisponível: …")` no máximo de 5 em 5 minutos; apanha `IllegalStateException` com `log.error`.

- [ ] **Step 1: Testes que falham** (`ProcessadorVetoresTest`, mocks de `ClienteIa`, `RepositorioVetores`, repositórios JPA, `ServicoCompatibilidade`):
  - `semAlteracoesNaoChamaPython` (hash e modelo iguais, `temVetor`) → `marcarAtualizado`, `clienteIa` nunca chamado, candidaturas atualizadas.
  - `textoVazioMarcaSemTexto`.
  - `gravaVetoresNaOrdem` (2 linhas → `gravarVetor` com os vetores certos e `hash`).
  - `pythonIndisponivelPropagaSemContarTentativas` → `IaIndisponivelException`, `registarFalha` nunca chamado.
  - `rejeicaoContaTentativaComEsperaCrescente` (tentativas 2 → `registarFalha(…, 3, agora+80 s, PENDENTE, …)`), `quintaFalhaPassaAErro`.
  - `modeloErradoNaoGrava` (`modelo "outro"`) → `IllegalStateException`, `gravarVetor` nunca chamado.
  - `cvNovoExtraiTexto`, `cvIlegivel422SegueSemTexto`, `cvRemovidoLimpaTexto`.
  - `entidadeApagadaRemoveLinha`.
  - `ProcessadorVetoresJob`: `desligadaNaoProcessa` (chave vazia → `processarLote` nunca chamado).
  - `ClienteIaTest` com `MockRestServiceServer`: envia o cabeçalho; 500 → `IaIndisponivelException`; 422 → `IaPedidoRejeitadoException(422, …)`; `saude()` com erro → empty.
- [ ] **Step 2:** `./mvnw -o -q test -Dtest='ProcessadorVetoresTest,ClienteIaTest'` → FAIL.
- [ ] **Step 3:** Implementar. Usar `Clock` injetado (`@Bean Clock` em `AgendamentoConfig` se ainda não existir) para `agora` testável.
- [ ] **Step 4:** Mesmos testes → PASS; `./mvnw -o -q test` → PASS.
- [ ] **Step 5: Commit** `feat(fase3): processamento dos vetores em segundo plano`.

### Task 10: Rotas de compatibilidade, recomendações e ordenação

**Files:**
- Create: `ia/recomendacoes/{RecomendacaoService,RecomendacoesResponse,VagaRecomendada,EstadoRecomendacoes}.java`, `ia/controller/CompatibilidadeController.java`
- Modify: `candidaturas/repository/CandidaturaRepository.java` (+ `daEmpresaPorCompatibilidade` com `order by c.compatibilidade desc nulls last, c.submetidaEm asc, c.id asc`), `ConsultaCandidaturaService.daEmpresa` (+ parâmetro `String ordenar`), `CandidaturaController.daEmpresa` (`@RequestParam(required=false) String ordenar`; valor diferente de `compatibilidade` → 400 `"Ordenação inválida. Utilize compatibilidade."`), `CandidaturaService.candidatar` (grava compatibilidade inicial via `ServicoCompatibilidade.calcular(…, EMPRESA)` + `valorParaGravar`)
- Test: `ia/recomendacoes/RecomendacaoServiceTest.java`, `ia/controller/CompatibilidadeControllerTest`-like testes de serviço: `CompatibilidadeConsultaTest` (ou métodos no `RecomendacaoServiceTest`), casos novos em `CandidaturaServiceTest` e `ConsultaCandidaturaServiceTest`.

**Interfaces:**
- Consumes: `ServicoCompatibilidade.calcular/calcularParaVagas`, `RepositorioVetores.estado/vagasAbertasMaisProximas/vagasAbertasRecentes`, `VagaService.paraResposta`, `AcessoCandidatura.paraLeitura`, `EstudanteAtual.obter`, `UsuarioAtual.temPapel`.
- Produces:
  - `enum EstadoRecomendacoes { PRONTO, A_CALCULAR, JA_CONFIRMOU }`; `record VagaRecomendada(VagaResponse vaga, CompatibilidadeResponse compatibilidade)`; `record RecomendacoesResponse(EstadoRecomendacoes estado, List<VagaRecomendada> itens, int pagina, int tamanho, long total)`.
  - `RecomendacaoService.recomendadas(Authentication, int pagina, int tamanho)`; `compatibilidadeDaVaga(Long vagaId, Authentication)`; `compatibilidadeDaCandidatura(Long candidaturaId, Authentication)` (Leitor ESTUDANTE se o autor for o dono, senão EMPRESA; se `CALCULADA`, candidatura ativa e valor diferente do guardado → `gravarCompatibilidade`).
  - Rotas: `GET /api/vagas/recomendadas` (`hasRole('ESTUDANTE')`, `size` 1–50, padrão 10; fora → 400 `"O tamanho da página deve estar entre 1 e 50."`), `GET /api/vagas/{id}/compatibilidade` (`hasRole('ESTUDANTE')`), `GET /api/candidaturas/{id}/compatibilidade` (`hasAnyRole('EMPRESA','ESTUDANTE','INSTITUICAO','ADMIN')` como o detalhe atual).

- [ ] **Step 1: Testes que falham:**
  - `recomendadas`: estudante com CONFIRMADA → `JA_CONFIRMOU`, itens vazios; vetor PENDENTE → `A_CALCULAR`; PRONTO com 3 vagas de compatibilidade 60/90/90 (a de 90 mais recente primeiro) → ordem `[90 recente, 90 antiga, 60]`, `total 3`; página 1 tamanho 2 → 1 item; `SEM_TEXTO` usa `vagasAbertasRecentes`.
  - `compatibilidadeDaVaga`: vaga não aberta e sem candidatura do estudante → `RecursoNaoEncontradoException`; vaga fechada mas com candidatura dele → devolve.
  - `compatibilidadeDaCandidatura`: atualiza o valor guardado quando difere e a candidatura está ativa; não grava se `CONFIRMADA`; leitor EMPRESA para a empresa (explicação "O perfil do estudante…").
  - `CandidaturaServiceTest.candidatarGravaCompatibilidade` (85.50) e `candidatarComIaACalcularGravaNull`.
  - `ConsultaCandidaturaServiceTest.ordenarPorCompatibilidadeUsaConsultaPropria`.
- [ ] **Step 2:** `./mvnw -o -q test -Dtest='RecomendacaoServiceTest,CandidaturaServiceTest,ConsultaCandidaturaServiceTest'` → FAIL.
- [ ] **Step 3:** Implementar. "Aberta" para `compatibilidadeDaVaga`: extrair a regra privada `CandidaturaService.aberta` para `vagas/service/RegrasVaga.aberta(Vaga, LocalDate hoje)` e reutilizá-la nos dois sítios.
- [ ] **Step 4:** `./mvnw -o -q test` → PASS.
- [ ] **Step 5: Commit** `feat(fase3): recomendações, detalhe da compatibilidade e ordenação dos candidatos`.

### Task 11: Administração da IA

**Files:**
- Create: `ia/controller/IaController.java`, `ia/servico/EstadoIaService.java`, `ia/dto/{EstadoIaResponse,RecalculoResponse}.java`
- Test: `ia/servico/EstadoIaServiceTest.java`

**Interfaces:**
- Consumes: `IaProperties.ligada`, `ClienteIa.saude`, `RepositorioVetores.contagens/marcarTodosPendentes`.
- Produces: `EstadoIaResponse(boolean ligada, String servico, String modelo, Map<EstadoVetor, Long> vetores)` (todas as chaves do enum presentes, 0 quando faltam); `RecalculoResponse(int marcados)`; rotas `GET /api/ia/estado` (`hasAnyRole('ADMIN','INSTITUICAO')`), `POST /api/ia/recalcular` (`hasRole('ADMIN')`, 202).

- [ ] **Step 1: Testes que falham:** desligada → `servico "DESLIGADO"`, `ClienteIa.saude` nunca chamado; ligada + saúde OK → `"DISPONIVEL"`, `modelo` vindo da saúde; ligada + empty → `"INDISPONIVEL"`, `modelo` da configuração; contagens completam as chaves em falta com 0; `recalcular` devolve o número do repositório.
- [ ] **Step 2:** `./mvnw -o -q test -Dtest=EstadoIaServiceTest` → FAIL.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** `./mvnw -o -q test` → PASS.
- [ ] **Step 5: Commit** `feat(fase3): estado e recálculo da IA para administração`.

### Task 12: Percurso completo e documentação

**Files:**
- Create: `scripts/e2e-fase3.sh`, `scripts/gerar-cv-pdf.py` (gera um PDF com texto, reutilizando a técnica de `tests/pdfs.py`)
- Create: `docs/api/ia.md`; Modify: `docs/api/{vagas,candidaturas,estudantes}.md`, `docs/{02,03,04,05,07}-*.md`, `docs/README.md` (histórico), `rotas.md`
- Create: memória (atualizar `roteiro-fases.md`)

- [ ] **Step 1:** Escrever `e2e-fase3.sh` no estilo de `e2e-fase2.sh` (base `gestao_estagios_e2e`, `trap` de limpeza, PIDs explícitos):
  - arranca o Python com `IA_CHAVE_SERVICO=e2e-chave uvicorn app.main:app --host 127.0.0.1 --port 8098` (a partir de `../gestao-estagios-ia`) e espera `/v1/saude`;
  - arranca o Spring na porta 8099 com `--app.ia.url=http://127.0.0.1:8098 --app.ia.chave=e2e-chave --app.ia.intervalo-ms=1000`;
  - percurso da spec §7 (empresa, 2 vagas com competências, estudante Java com CV de texto e documentos validados como no e2e-fase2, espera por `vetores.PENDENTE == 0` em `/api/ia/estado` até 60 s, recomendações com a vaga Java primeiro, 4 componentes, candidatura com `compatibilidade` não nula, `ordenar=compatibilidade`, `ordenar=xpto` → 400, 404 na compatibilidade de uma candidatura de outra empresa);
  - segunda parte: pára o Python, grava o perfil (200), `/api/ia/estado` → `INDISPONIVEL`, recomendações → `A_CALCULAR` (o perfil foi marcado PENDENTE), e confirma em `psql` que `tentativas = 0`.
  - Cada verificação imprime `OK`/`FALHOU` e o fim `TODOS OS PASSOS OK`.
- [ ] **Step 2:** `scripts/e2e-fase3.sh` → `TODOS OS PASSOS OK`. Corrigir o que falhar com systematic-debugging (as consultas SQL do Task 6 só são exercidas aqui).
- [ ] **Step 3:** `scripts/e2e-fase1.sh` e `scripts/e2e-fase2.sh` → `TODOS OS PASSOS OK` (sem regressões); `./mvnw -o -q test` → PASS.
- [ ] **Step 4:** Atualizar a documentação listada (spec §8) e a memória `roteiro-fases.md` (Fase 3 concluída).
- [ ] **Step 5: Commit** `test(fase3): percurso completo e documentação` (backend) e, no Python, `docs: README atualizado` se mudou.
