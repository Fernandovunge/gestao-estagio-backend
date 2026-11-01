# Documentos de apoio e estágio externo — Plano de implementação (backend)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A coordenação publica documentos de apoio com destinatários; o estudante regista um estágio numa empresa fora do sistema, que a coordenação aprova e o orientador acompanha no lugar da empresa.

**Architecture:** Migração V13 (duas tabelas novas, colunas novas em `estagio`, `empresa` e `ficha_empresa`). Dois módulos novos: `apoio/` (documentos de apoio) e `externos/` (pedido e aprovação). O estágio externo reutiliza o estágio, a presença e a avaliação; a diferença fica num único sítio de acesso, `AcessoEstagio.ehAcompanhante`: supervisor no estágio normal, orientador no externo.

**Tech Stack:** Spring Boot 4, JPA/Hibernate 6 (`ddl-auto: validate`), Flyway, PostgreSQL, JUnit 5 + Mockito + AssertJ.

**Spec:** `docs/superpowers/specs/2026-11-01-documentos-apoio-estagio-externo-design.md`

## Global Constraints

- A próxima migração é **V13** (`V13__documentos_apoio_e_estagio_externo.sql`); tudo em português, tabelas no singular.
- Testes nunca na base de trabalho `gestao_estagios`: `SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/gestao_estagios_teste ./mvnw -o test` (base recriada antes).
- Mensagens exatas da spec:
  - `Escolha pelo menos um destinatário.` (400)
  - `Já tem um estágio.` (422)
  - `Tem um estágio externo em curso ou por aprovar.` (422, candidatar e rotas de vagas do estudante)
  - `Esta empresa já está registada no sistema (<nome>).` (aviso na fila)
  - `O acompanhamento não pode coincidir com o horário na empresa.` (422)
  - `Retirada: o estudante tem um estágio externo.` (histórico das candidaturas retiradas)
- Documentos de apoio: PDF ou `.docx`, até **10 MB**. Comprovativo e ficha assinada: PDF até **5 MB**.
- Estados do pedido: `PENDENTE`, `APROVADO`, `REJEITADO`, `CANCELADO`. Motivo da rejeição: 10–500 caracteres.
- Fora do alcance, os acessos respondem **404**, como no resto do módulo de estágios.

## Review Focus

1. **Estágio sem vaga nem candidatura** em todas as leituras (`EstagioMapper`, listas do estudante/orientador/coordenação, painel `estagiosPorCurso`): nada pode dar `NullPointerException`. Testes na Tarefa 1 (mapper) e na Tarefa 5 (listas).
2. **Orientador num estágio normal** a tentar validar o diário ou preencher a ficha → 404. Teste na Tarefa 6.
3. **Supervisor de outra empresa ou estudante a abrir o comprovativo** de um pedido → 404. Teste na Tarefa 5.
4. **`.docx` falso** (ZIP qualquer, ou PDF renomeado) e ficheiros acima de 10 MB → recusados. Teste na Tarefa 2.
5. **Acompanhamento que toca o horário só na fronteira** (ex.: empresa 09:00–17:00, acompanhamento 17:00–18:00) → aceite; que se sobrepõe num minuto → 422. Teste na Tarefa 6.

---

### Task 1: Migração V13, entidades e estágio sem vaga

**Files:**
- Create: `src/main/resources/db/migration/V13__documentos_apoio_e_estagio_externo.sql`
- Modify: `estagios/entity/Estagio.java`, `empresas/entity/EstadoAprovacaoEmpresa.java`, `avaliacao/entity/FichaEmpresa.java`, `estagios/service/EstagioMapper.java`, `painel/repository/ConsultasPainel.java` (`empresas()`, `empresasAprovadas()`), `empresas/service/EmpresaService.java` (`listarEmpresas`)
- Create: `apoio/entity/DocumentoApoio.java`, `apoio/repository/DocumentoApoioRepository.java`, `externos/entity/PedidoEstagioExterno.java`, `externos/entity/EstadoPedidoExterno.java`, `externos/repository/PedidoEstagioExternoRepository.java`
- Test: `estagios/service/EstagioMapperTest.java` (novo), `painel/repository/ConsultasPainelTest.java`, `empresas/service/EmpresaServiceTest.java` (o existente)

**Interfaces:**
- Produces:
  - `Estagio`: `candidatura` e `vaga` opcionais; `boolean externo`; `Instant horarioConfirmadoEm`; `String acompanhamento`.
  - `EstadoAprovacaoEmpresa.EXTERNA`.
  - `FichaEmpresa.ficheiro` (`Ficheiro`, opcional).
  - `DocumentoApoio` (campos da spec; `boolean paraEstudantes, paraOrientadores, paraSupervisores`).
  - `PedidoEstagioExterno` (campos da spec, `EstadoPedidoExterno estado`, `Estudante estudante`, `Ficheiro comprovativo`, os campos do horário iguais aos do `Estagio`: `diasTrabalho`, `horaEntrada`, `horaSaida`, `pausaMinutos`, `modalidade`, `diasPresenciais`, `local*`).
  - `PedidoEstagioExternoRepository.existsByEstudante_IdAndEstadoIn(Long, Collection<EstadoPedidoExterno>)`.

V13:
- `estagio.candidatura_id` e `vaga_id` sem `NOT NULL`; `externo BOOLEAN NOT NULL DEFAULT FALSE`; `horario_confirmado_em TIMESTAMPTZ`; `acompanhamento VARCHAR(200)`; `CHECK (externo OR candidatura_id IS NOT NULL)`.
- `ck_empresa_estado_aprovacao` com `EXTERNA`.
- `ficha_empresa.ficheiro_id` (FK `ficheiro`).
- `documento_apoio` e `pedido_estagio_externo`, com `CHECK (para_estudantes OR para_orientadores OR para_supervisores)` e o `CHECK` dos estados.
- Índice único parcial: um pedido `PENDENTE` por estudante.

- [ ] **Step 1: Write the failing tests**
  - `EstagioMapperTest.estagioExternoSemVagaMapeiaComVagaNula`: o mapper devolve `vaga = null` e `externo = true` (acrescentar `boolean externo` e `String acompanhamento` ao `EstagioResponse`).
  - `EmpresaServiceTest.listarEmpresasNaoMostraAsExternas`: o repositório é chamado com o filtro `estadoAprovacao <> EXTERNA` (novo método `findByEstadoAprovacaoNot(EXTERNA, pageable)`).
  - `ConsultasPainelTest`: `empresas()` não conta as `EXTERNA` (inserir uma empresa EXTERNA no teste de integração e verificar a diferença).
- [ ] **Step 2: Run** `./mvnw -o test -Dtest='EstagioMapperTest,EmpresaServiceTest,ConsultasPainelTest'` — Expected: FAIL (compilação: `externo`/`EXTERNA` não existem).
- [ ] **Step 3: Implement** a migração, as entidades, o mapper com `vaga` nula e os dois filtros.
- [ ] **Step 4: Run** os mesmos testes e depois `bash scripts/verificar-esquema.sh` — Expected: PASS e `ESQUEMA OK`.
- [ ] **Step 5: Commit** `feat(externo): V13 e entidades dos documentos de apoio e do estágio externo`

### Task 2: Guardar documentos PDF ou Word

**Files:**
- Modify: `shared/armazenamento/ArmazenamentoFicheiros.java`
- Create: `shared/armazenamento/ValidadorDocumento.java`
- Test: `shared/armazenamento/ValidadorDocumentoTest.java`, `ArmazenamentoFicheirosTest.java`

**Interfaces:**
- Produces:
  - `ArmazenamentoFicheiros.guardarDocumento(MultipartFile f, String pasta, Usuario dono): Ficheiro`, até `LIMITE_RELATORIO_BYTES` (10 MB). Grava `.pdf` ou `.docx` com o `tipoConteudo` certo.
  - `ValidadorDocumento.tipo(MultipartFile): String`, que devolve `application/pdf` ou `application/vnd.openxmlformats-officedocument.wordprocessingml.document`, ou lança 400 `Só são aceites ficheiros PDF ou Word (.docx).`

Um `.docx` válido tem o tipo declarado do Word, começa por `PK\x03\x04` e contém a entrada `word/document.xml` (ler com `java.util.zip.ZipInputStream`).

- [ ] **Step 1: Write the failing tests**
  - `aceitaPdf`, `aceitaDocx` (ZIP gerado no teste com `word/document.xml`), `recusaZipSemWordDocument`, `recusaPdfComTipoWord`, `recusaDoc`.
  - `guardarDocumentoAcimaDe10MbDa413`.
- [ ] **Step 2: Run** `./mvnw -o test -Dtest='ValidadorDocumentoTest,ArmazenamentoFicheirosTest'` — Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** `feat(apoio): guardar documentos PDF ou Word`

### Task 3: Documentos de apoio (serviço e rotas)

**Files:**
- Create: `apoio/dto/DocumentoApoioRequest.java`, `apoio/dto/DocumentoApoioResponse.java`, `apoio/service/DocumentoApoioService.java`, `apoio/controller/DocumentoApoioController.java`
- Test: `apoio/service/DocumentoApoioServiceTest.java`

**Interfaces:**
- Consumes: `guardarDocumento` (Tarefa 2), `DocumentoApoio` (Tarefa 1), `ContaService.instituicaoDoAutor`.
- Produces: as rotas da spec (Parte 1). `DocumentoApoioRequest(titulo, descricao, paraEstudantes, paraOrientadores, paraSupervisores)`. A resposta traz `id`, os campos, `ativo`, `ficheiro` (`FicheiroResponse`), `publicadoPor` e as datas.

- [ ] **Step 1: Write the failing tests**
  - `publicarSemDestinatarioDa400` (mensagem exata).
  - `publicarGuardaNaInstituicaoDoAutor`.
  - `paraMimDoEstudanteSoTrazAtivosParaEstudantes`.
  - `paraMimDoOrientadorESupervisor`.
  - `ficheiroRetiradoParaDestinatarioDa404`.
  - `ficheiroNaoDestinadoDa404`.
  - `coordenacaoVeTambemOsRetirados`.
  - `substituirFicheiroApagaOAnteriorDepoisDoCommit`.
  - `editarMudaDestinatarios`.
- [ ] **Step 2: Run** `./mvnw -o test -Dtest=DocumentoApoioServiceTest` — Expected: FAIL.
- [ ] **Step 3: Implement.** Os pedidos multipart têm duas partes: `ficheiro` e `dados` (JSON, `@RequestPart`). O `GET /{id}/ficheiro` usa `RespostaFicheiro`, como os outros ficheiros.
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** `feat(apoio): documentos de apoio da coordenação com destinatários`

### Task 4: Pedido de estágio externo (estudante) e afastamento das vagas

**Files:**
- Create: `externos/dto/PedidoExternoRequest.java`, `externos/dto/PedidoExternoResponse.java`, `externos/service/PedidoExternoService.java`, `externos/service/EstagioExternoAtivo.java`, `externos/controller/PedidoExternoController.java`
- Modify: `candidaturas/service/CandidaturaService.java` (`candidatar`), `vagas/controller/VagaController.java` (GET para ESTUDANTE), `ia/controller/CompatibilidadeController.java` (`/vagas/recomendadas`, `/vagas/{id}/compatibilidade`), `perfil/dto/MeResponse.java`, `perfil/MeService.java`
- Test: `externos/service/PedidoExternoServiceTest.java`, `candidaturas/service/CandidaturaServiceCandidatarTest.java`, `perfil/MeServiceTest.java`

**Interfaces:**
- Consumes: `PedidoEstagioExterno` (Tarefa 1), `guardarPdf` (5 MB, pasta `externos`).
- Produces:
  - `EstagioExternoAtivo.estado(Long estudanteId): Optional<EstadoPedidoExterno>` (PENDENTE ou APROVADO).
  - `EstagioExternoAtivo.exigirSemExterno(Long estudanteId)`, que lança 422 `Tem um estágio externo em curso ou por aprovar.`
  - `MeResponse.estagioExterno` (`record EstagioExternoResumo(String estado)`, ou `null`).
  - `PedidoExternoRequest` com os campos do pedido. O horário usa os mesmos nomes de `PreparacaoRequest`, sem `supervisorId`: `dataInicio`, `dataFim`, `diasTrabalho`, `horaEntrada`, `horaSaida`, `pausaMinutos`, `modalidade`, `diasPresenciais`, `local`.

- [ ] **Step 1: Write the failing tests**
  - `criarGuardaPendenteComComprovativo`.
  - `segundoPendenteDa422` (`Já tem um pedido por decidir.`).
  - `comEstagioDa422` (`Já tem um estágio.`).
  - `horarioAbaixoDas80HorasDa422`: a mesma regra e a mesma mensagem de `EstagioService.exigirHorasMinimas`; extrair essa regra para `CalculoHoras`, para ser partilhada.
  - `presencialSemLocalDa400`.
  - `cancelarSoPendente`.
  - `CandidaturaServiceCandidatarTest.comPedidoExternoDa422`.
  - `MeServiceTest.estudanteComPedidoPendenteTrazEstagioExterno`.
- [ ] **Step 2: Run** — Expected: FAIL.
- [ ] **Step 3: Implement.** As rotas de vagas e recomendações do estudante chamam `exigirSemExterno` no início, só quando o autor tem o papel ESTUDANTE.
- [ ] **Step 4: Run** `./mvnw -o test -Dtest='PedidoExternoServiceTest,CandidaturaServiceCandidatarTest,MeServiceTest'` — Expected: PASS.
- [ ] **Step 5: Commit** `feat(externo): pedido do estudante; sem vagas nem candidaturas enquanto houver um`

### Task 5: Aprovação pela coordenação

**Files:**
- Create: `externos/service/AprovacaoExternoService.java`, `externos/controller/AprovacaoExternoController.java`, `externos/dto/AprovarRequest.java`, `externos/dto/PedidoExternoCoordResponse.java`
- Create: `estagios/service/PreparacaoEstagio.java`, que concentra o que `EstagioService.preparar` faz ao horário: horas semanais, dias presenciais, local e as 80 h
- Modify: `estagios/service/EstagioService.java` (passa a usar `PreparacaoEstagio`), `candidaturas/service/EncerramentoCandidaturas.java` (novo `retirarAtivasDoEstudante(Long estudanteId, String observacao)`), `empresas/repository/EmpresaRepository.java` (`findByNif`)
- Test: `externos/service/AprovacaoExternoServiceTest.java`, `estagios/service/EstagioServicePreparacaoTest.java` (continua verde)

**Interfaces:**
- Consumes: Tarefas 1 e 4.
- Produces:
  - `PreparacaoEstagio.aplicar(Estagio e, HorarioEstagio h)`, com `record HorarioEstagio(dataInicio, dataFim, diasTrabalho, horaEntrada, horaSaida, pausaMinutos, modalidade, diasPresenciais, LocalRequest local)`.
  - `AprovacaoExternoService.aprovar(Long pedidoId, Long orientadorId, Authentication): PedidoExternoCoordResponse` e `rejeitar(Long pedidoId, String motivo, Authentication)`.
  - A resposta da coordenação traz `avisoNif` (String ou `null`).

Aprovar, numa transação:
1. Empresa: procura pelo NIF (que é único). Se existir, reutiliza-a, seja EXTERNA ou parceira (no caso da parceira, a coordenação já viu o aviso). Se não existir, cria uma `EXTERNA`, sem conta, com os dados do pedido.
2. Estágio `externo = true`, `EM_PREPARACAO`, com o orientador, sem supervisor, e o horário aplicado por `PreparacaoEstagio`.
3. Retira as candidaturas ativas do estudante, com a mensagem da spec.
4. Histórico do estágio `CRIADO` com a origem `COORDENACAO`.
5. Pedido `APROVADO`.

A avaliação nasce no arranque, como hoje (`TransicoesEstagio.iniciarSePronto`).

- [ ] **Step 1: Write the failing tests**
  - `aprovarCriaEmpresaExternaEEstagioSemCandidatura`.
  - `aprovarReutilizaEmpresaPeloNif`.
  - `aprovarRetiraCandidaturasAtivas`.
  - `aprovarPedidoNaoPendenteDa422` (`O pedido já foi decidido.`).
  - `aprovarComOrientadorDeOutraInstituicaoDa404`.
  - `rejeitarGuardaMotivo`.
  - `listaAvisaNifRegistado` (mensagem exata).
  - `comprovativoDeOutraInstituicaoDa404`.
  - `ConsultaEstagioServiceTest.listasComEstagioExternoNaoRebentam`.
- [ ] **Step 2: Run** — Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `./mvnw -o test -Dtest='AprovacaoExternoServiceTest,EstagioServicePreparacaoTest,ConsultaEstagioServiceTest'` — Expected: PASS.
- [ ] **Step 5: Commit** `feat(externo): aprovação pela coordenação cria a empresa externa e o estágio`

### Task 6: O orientador faz o papel da empresa no estágio externo

**Files:**
- Modify: `estagios/service/AcessoEstagio.java`, `estagios/service/RegistoService.java`, `estagios/service/TarefaService.java`, `estagios/service/DiaEspecialService.java`, `estagios/service/Pendencias.java`, `estagios/service/EstagioService.java`, `avaliacao/service/AcessoAvaliacao.java`, `avaliacao/service/FichaService.java`
- Modify (rotas: `SUPERVISOR` → `SUPERVISOR` e `ORIENTADOR`): `RegistoController`, `TarefaController`, `DiaEspecialController`, `FichaController`
- Modify: `estagios/controller/EstagioController.java` (`PATCH /{id}/confirmar-horario`, `PATCH /{id}/acompanhamento`)
- Create: `estagios/dto/AcompanhamentoRequest.java` (`List<DayOfWeek> dias`, `LocalTime inicio`, `LocalTime fim`)
- Test: `AcessoEstagioTest`, `RegistoServiceTest`, `PendenciasTest`, `EstagioServicePreparacaoTest`, `FichaServiceTest`

**Interfaces:**
- Produces:
  - `AcessoEstagio.ehAcompanhante(Estagio, Authentication)`: `ehSupervisor || (e.isExterno() && ehOrientador)`.
  - `AcessoEstagio.doAcompanhante(Long, Authentication): Estagio`.
  - `AcessoAvaliacao.doAcompanhante(Long, Authentication)`.
  - Substitui `doSupervisor`/`ehSupervisor` nas ações de validar, devolver, marcar falta, tarefas, dias especiais e ficha.
  - `EstagioService.confirmarHorario(Long id, HorarioEstagio correcoes /* opcional */, Authentication)`, só para o orientador de um externo `EM_PREPARACAO`; grava `horarioConfirmadoEm`.
  - `EstagioService.definirAcompanhamento(Long id, AcompanhamentoRequest, Authentication)`: guarda `SEG,QUA 16:00-17:00`, ou 422 se coincidir.

Regra "coincidir": num dia que esteja nos dois, `inicio < horaSaida && fim > horaEntrada`. Tocar só na fronteira não conta.

`Pendencias.de`: no externo, em vez de "Falta o supervisor." usa `Falta o orientador confirmar o horário.` quando `horarioConfirmadoEm == null`.

- [ ] **Step 1: Write the failing tests**
  - `orientadorDoExternoValidaRegisto`.
  - `orientadorDeEstagioNormalNaoValidaDa404`.
  - `supervisorContinuaAValidarNoNormal`.
  - `externoSemSupervisorNaoTemEssaPendencia`.
  - `externoSemHorarioConfirmadoTemPendencia`.
  - `confirmarHorarioSoOrientadorDoExterno`.
  - `acompanhamentoNaFronteiraAceite` (empresa 09:00–17:00, acompanhamento 17:00–18:00).
  - `acompanhamentoSobrepostoDa422` (16:59–18:00, mensagem exata).
  - `orientadorTranscreveFichaNoExterno`.
- [ ] **Step 2: Run** — Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** a suíte inteira — Expected: PASS (os testes do supervisor continuam verdes).
- [ ] **Step 5: Commit** `feat(externo): o orientador valida, gere tarefas e transcreve a ficha no estágio externo`

### Task 7: Ficha assinada em PDF, e2e e documentação

**Files:**
- Modify: `avaliacao/controller/FichaController.java` (`POST /api/estagios/{id}/avaliacao/ficha/ficheiro` para o ESTUDANTE de um externo; `GET …/ficheiro` para quem lê a ficha), `avaliacao/service/FichaService.java`, `FichaResponse` (`ficheiro`)
- Create: `scripts/e2e-externo.sh`, `docs/api/documentos-apoio.md`, `docs/api/estagios-externos.md`
- Modify: `docs/api/README.md`, `docs/api/estagios.md`, `docs/api/avaliacoes.md`, `docs/03-arquitetura.md` (V13 e os módulos `apoio/` e `externos/`), `docs/04-fluxos.md`, `docs/07-estado-e-proximas-fases.md`, `docs/README.md`
- Test: `FichaServiceTest`

- [ ] **Step 1: Write the failing tests**
  - `estudanteDoExternoEnviaFichaAssinada`.
  - `estudanteDeEstagioNormalNaoEnviaDa404`.
  - `submeterFichaNoExternoExigeOPdf` (`Envie primeiro a ficha assinada pela empresa.`).
- [ ] **Step 2: Run** — Expected: FAIL.
- [ ] **Step 3: Implement.** O e2e segue o percurso da spec, numa base temporária e numa porta própria (8094):
  1. documentos de apoio para estudantes e para orientadores, e cada um vê os seus;
  2. pedido, aviso do NIF e aprovação;
  3. horário confirmado e acompanhamento;
  4. presença validada pelo orientador;
  5. ficha em PDF transcrita, relatório e classificação.
- [ ] **Step 4: Run** a suíte inteira, `bash scripts/e2e-externo.sh` e os outros e2e — Expected: tudo verde, `TODOS OS PASSOS OK`.
- [ ] **Step 5: Commit** `feat(externo): ficha assinada em PDF; e2e e documentação`

---

## Notas da revisão do plano (contra a spec)

- A ficha assinada usa a base de rotas que já existe (`/api/estagios/{id}/avaliacao/ficha/ficheiro`), e não `/api/avaliacoes/{id}/…` como está escrito na spec. As rotas da ficha já vivem aí.
- A avaliação de um estágio externo nasce no arranque do estágio, como nos outros (a spec diz "como nos outros estágios").
- Mensagens que a spec deixava em aberto: `Já tem um pedido por decidir.`, `O pedido já foi decidido.`, `Falta o orientador confirmar o horário.`, `Envie primeiro a ficha assinada pela empresa.`, `Só são aceites ficheiros PDF ou Word (.docx).`
