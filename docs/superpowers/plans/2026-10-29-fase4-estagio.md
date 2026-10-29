# Fase 4 — Estágio e acompanhamento — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Estágio criado automaticamente a partir da candidatura confirmada, preparado pela empresa e pela coordenação, iniciado e concluído sozinho, com registo diário, dias especiais, tarefas (conclusão por silêncio), observações do orientador e indicadores para a Fase 5.

**Architecture:** O pacote novo `estagios/` tem entidades JPA, serviços por assunto e uma classe pura `ResumoEstagio`, que calcula os indicadores a partir dos dados e do "hoje". `AcessoEstagio` decide quem vê e quem faz o quê (404 fora do alcance). Uma tarefa agendada (`TransicoesEstagioJob`) inicia e conclui os estágios, um por transação. A candidatura confirmada cria o estágio na mesma transação.

**Tech Stack:** Spring Boot 4.1.1, Java 21, JPA/Hibernate, Flyway, PostgreSQL, JUnit 5 + Mockito + AssertJ, e2e em bash.

**Spec:** `docs/superpowers/specs/2026-10-29-fase4-estagio-design.md`

## Global Constraints

- Migração `V15__estagios.sql`. Maven sempre `./mvnw -o`.
- Fuso `Africa/Luanda` para "hoje". Injetar o `Clock` do `AgendamentoConfig` e usar `LocalDate.now(relogio.withZone(RegrasVaga.LUANDA))`. Nada de `LocalDate.now()` sem relógio.
- Configuração em `app.estagios` (classe `EstagiosProperties`):
  - `prazo-registo-dias: 3`
  - `prazo-correcao-dias: 3`
  - `prazo-reabrir-tarefa-dias: 3`
  - `prazo-editar-observacao-horas: 24`
  - `duracao-maxima-meses: 12`
  - `transicoes-cron: "0 5 * * * *"`
- Formato de erro `{"mensagem": "..."}`:
  - 404 (`RecursoNaoEncontradoException`) fora do alcance de quem pede;
  - 409 (`RecursoDuplicadoException`) para duplicados;
  - 422 (`RegraNegocioException`) para regras;
  - 400 para validação do pedido.
- Papéis: `ESTUDANTE`, `EMPRESA`, `SUPERVISOR`, `ORIENTADOR`, `INSTITUICAO`, `ADMIN`.
  - O id do `Estudante`, do `Supervisor` e do `Orientador` é o id do `Usuario`.
  - A empresa obtém-se com `EmpresaAtual.obter(autor)`.
  - "Ativo" = `usuario.contaAtiva`.
- Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Nunca adicionar `.env` nem `src/main/java/.../estudantes/entity/EstudanteIdioma.java` (alteração do utilizador).
- Trabalho na branch `fase4-estagio`.

## Decisões do plano (refinam a spec)

- **Filtro `atrasado=true` na lista:** `estado = EM_PREPARACAO and dataInicio < hoje`, calculado em SQL. Um estágio sem pendências com a data já passada só fica nesse filtro até à próxima volta da tarefa (no máximo 1 hora). No detalhe, `atrasado` usa a regra completa da spec (com pendências).
- **`diasTrabalho`** é guardado como texto `MONDAY,TUESDAY,…` por um `AttributeConverter<Set<DayOfWeek>, String>`, por ordem da semana.
- **"Estágio ativo" para a regra da Fase 2:** existe um estágio do estudante com estado diferente de `INTERROMPIDO`. Fica em `EstagioRepository.existsByEstudante_IdAndEstadoNot(id, INTERROMPIDO)`.
- **Prazo de registo:** um dia `d` regista-se enquanto `hoje ≤ d + prazoRegistoDias`. É `noPrazo` se a primeira submissão aconteceu nesse período (é sempre verdade quando se aceita; o campo fica para quando os prazos mudarem).
- **Prazo de correção:** termina em `devolvidoEm + prazoCorrecaoDias` (instante). Fora dele o registo `DEVOLVIDO` fica fixo.
- **Data de confirmação da candidatura:** usa-se `candidatura.atualizadaEm` no momento da criação, guardado em `estagio.confirmado_em`. Coluna acrescentada à spec para validar `dataInicio ≥ confirmação`.

## Review Focus

1. **Registo à meia-noite de Luanda:** o dia 10 regista-se até 13 às 23:59 de Luanda (já 22:59 UTC), mas não às 00:00 do dia 14.
2. **Confirmação concorrente da oferta:** cria exatamente um estágio (`candidatura_id` único); a falha de criação desfaz a confirmação.
3. **Supervisor que perde o papel:** quando a empresa troca o supervisor, o anterior deixa de ver o estágio (404) logo a seguir.
4. **Indicadores sem dias:** um estágio que começa hoje, um com `dataFim` no passado ou um com todos os dias especiais não dá divisão por zero (`assiduidade` e `pontualidade` a `null`).
5. **Tarefa reaberta e concluída de novo:** o novo prazo de 3 dias para reabrir conta a partir da nova conclusão; `reaberturas` acumula.

---

### Task 1: Migração, entidades, repositórios e configuração

**Files:**
- Create: `src/main/resources/db/migration/V15__estagios.sql`
- Create in `src/main/java/com/insutec/gestao_estagios/estagios/`:
  - `EstagiosProperties.java`;
  - `entity/`: `Estagio`, `EstadoEstagio`, `DiasTrabalhoConverter`, `HistoricoEstagio`, `EventoEstagio`, `OrigemEstagio`, `PedidoInterrupcao`, `EstadoPedido`, `RegistoDiario`, `EstadoRegisto`, `DiaEspecial`, `TipoDiaEspecial`, `Tarefa`, `EstadoTarefa`, `HistoricoTarefa`, `Observacao`;
  - `repository/`: um por entidade principal (`EstagioRepository`, `HistoricoEstagioRepository`, `PedidoInterrupcaoRepository`, `RegistoDiarioRepository`, `DiaEspecialRepository`, `TarefaRepository`, `HistoricoTarefaRepository`, `ObservacaoRepository`).
- Delete: a pasta vazia `src/main/java/com/insutec/gestao_estagios/acompanhamento/`.
- Modify: `application.yaml` (bloco `app.estagios`).
- Test: `src/test/java/com/insutec/gestao_estagios/estagios/entity/DiasTrabalhoConverterTest.java`.

**Interfaces:**
- Produces:
  - **Enums:**
    - `EstadoEstagio { EM_PREPARACAO, EM_CURSO, CONCLUIDO, INTERROMPIDO }` com `boolean finalizado()`
    - `EventoEstagio { CRIADO, PREPARADO, ORIENTADOR_ATRIBUIDO, SUPERVISOR_TROCADO, DATA_FIM_ALTERADA, INICIADO, CONCLUIDO, PEDIDO_INTERRUPCAO, PEDIDO_RECUSADO, INTERROMPIDO }`
    - `OrigemEstagio { ESTUDANTE, EMPRESA, SUPERVISOR, ORIENTADOR, COORDENACAO, SISTEMA }`
    - `EstadoPedido { ABERTO, ACEITE, RECUSADO }`
    - `EstadoRegisto { SUBMETIDO, VALIDADO, DEVOLVIDO }`
    - `TipoDiaEspecial { FERIADO_DISPENSA, FALTA_JUSTIFICADA }`
    - `EstadoTarefa { ABERTA, CONCLUIDA, CANCELADA }`
  - **`Estagio`:** campos como na spec §11, mais `confirmadoEm` (Instant). Associações `@ManyToOne(LAZY)`: `candidatura`, `estudante`, `vaga`, `empresa`, `supervisor`, `orientador`. `@Version versao`. `Set<DayOfWeek> diasTrabalho` com `@Convert`.
  - **`RegistoDiario`:**
    - `@ManyToMany Set<Tarefa> tarefas`, ligado por `registo_tarefa`;
    - `BigDecimal horas`, `LocalDate data`, `@Version`.
  - **`Tarefa`:** `Instant concluidaEm`, `Usuario concluidaPor`, `boolean conclusaoPeloEstudante`, `Boolean noPrazo`, `int reaberturas`, `@Version`.
  - **`EstagioRepository`:**
    - `Optional<Estagio> findByCandidatura_Id(Long)`
    - `boolean existsByEstudante_IdAndEstadoNot(Long, EstadoEstagio)`
    - `Optional<Estagio> findFirstByEstudante_IdOrderByIdDesc(Long)`
    - `@Lock(PESSIMISTIC_WRITE) @Query Optional<Estagio> findByIdParaAtualizar(Long)`
    - `List<Long> idsPorEstado(EstadoEstagio)` (JPQL `select e.id`)
    - `Page<Estagio> pesquisar(Long estudanteId, Long empresaId, Long supervisorId, Long orientadorId, Long instituicaoId, EstadoEstagio estado, boolean atrasado, LocalDate hoje, Pageable)`. Cada filtro `null` não filtra; `instituicaoId` compara com `estudante.instituicao.id`.
  - **`PedidoInterrupcaoRepository`:** `Optional<PedidoInterrupcao> findByEstagio_IdAndEstado(Long, EstadoPedido)`.
  - **`RegistoDiarioRepository`:**
    - `Optional<RegistoDiario> findByEstagio_IdAndData(Long, LocalDate)`
    - `List<RegistoDiario> findByEstagio_Id(Long)`
    - `Page<RegistoDiario> pesquisar(Long estagioId, LocalDate de, LocalDate ate, EstadoRegisto estado, Pageable)`, com os mesmos valores-sentinela de datas da segurança: `LocalDate.of(1900,1,1)` e `LocalDate.of(2999,12,31)`.
  - **`DiaEspecialRepository`:** `Optional<DiaEspecial> findByEstagio_IdAndData(Long, LocalDate)`, `List<DiaEspecial> findByEstagio_IdOrderByData(Long)`.
  - **`TarefaRepository`:** `List<Tarefa> findByEstagio_IdOrderByDataPrevista(Long)`, `List<Tarefa> findByEstagio_IdAndEstado(Long, EstadoTarefa)`.
  - **`ObservacaoRepository`:** `List<Observacao> findByEstagio_IdOrderByCriadoEmDesc(Long)`, `List<Observacao> findByRegisto_IdOrderByCriadoEmDesc(Long)`, `long countByEstagio_Id(Long)`.

**SQL (pontos que a spec não fixa):**
- `estagio.candidatura_id` com `unique`.
- `pedido_interrupcao`: `create unique index ux_pedido_aberto on pedido_interrupcao(estagio_id) where estado = 'ABERTO'`.
- `registo_diario`: `unique(estagio_id, data)`, `horas numeric(3,1) check (horas between 0.5 and 12)`.
- `dia_especial`: `unique(estagio_id, data)`.
- `registo_tarefa`: chave primária `(registo_id, tarefa_id)`, com `on delete cascade` dos dois lados.
- Índices em `estagio(estudante_id)`, `estagio(empresa_id)`, `estagio(supervisor_id)`, `estagio(orientador_id)`, `estagio(estado)`.
- Os textos dos enums são `varchar(30)`.

- [ ] **Step 1: Write failing test** `DiasTrabalhoConverterTest`:
  - `{FRIDAY, MONDAY}` → `"MONDAY,FRIDAY"`;
  - `"MONDAY,FRIDAY"` → o conjunto;
  - `null`/`""` → conjunto vazio;
  - conjunto vazio → `null`.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest=DiasTrabalhoConverterTest`. Expected: FAIL (não compila).
- [ ] **Step 3:** Implement the migration, the entities, the repositories, the properties and the yaml block.
- [ ] **Step 4:** Run `./mvnw -o test -Dtest='DiasTrabalhoConverterTest,GestaoEstagiosApplicationTests'`. Expected: PASS (o `ddl validate` e as queries JPQL validam no arranque).
- [ ] **Step 5:** Commit `feat(fase4): tabelas e entidades do estágio`.

### Task 2: Criação a partir da candidatura, pendências e nova regra da Fase 2

**Files:**
- Create: `estagios/service/Pendencias.java` (classe pura), `estagios/service/CriacaoEstagio.java`, `estagios/service/HistoricoEstagios.java`.
- Modify: `candidaturas/service/CandidaturaService.java` (`confirmar` e `candidatar`), `ia/recomendacoes/RecomendacaoService.java`.
- Test: `estagios/service/PendenciasTest.java`, `estagios/service/CriacaoEstagioTest.java`, e adaptar `CandidaturaServiceCandidatarTest`, `CandidaturaServiceRespostasTest` e `RecomendacaoServiceTest`.

**Interfaces:**
- Produces:
  - `Pendencias.de(Estagio e, SituacaoDocumental docs) -> List<String>`. Textos e ordem exatos:
    1. `"Falta o supervisor."`
    2. `"Falta o orientador."`
    3. `"Faltam as datas de início e fim."`
    4. `"Faltam as horas semanais e os dias de trabalho."`
    5. `"Documentos por validar: " + String.join(", ", obrigatoriosEmFalta ∪ pendentes ∪ rejeitados)`, só se `!docs.documentosValidados()`.
  - `Pendencias.atrasado(Estagio e, List<String> pendencias, LocalDate hoje) -> boolean`: `EM_PREPARACAO && dataInicio != null && hoje.isAfter(dataInicio) && !pendencias.isEmpty()`.
  - `HistoricoEstagios.registar(Estagio e, EventoEstagio ev, OrigemEstagio o, Usuario autor /*null = sistema*/, String detalhe)`.
  - `CriacaoEstagio.criar(Candidatura c) -> Estagio`: `@Transactional` (participa na transação de quem chama). Estado `EM_PREPARACAO`, `confirmadoEm = Instant.now(relogio)`, histórico `CRIADO` (origem `ESTUDANTE`).
  - `EstagioRepository.existsByEstudante_IdAndEstadoNot` passa a ser usado em `candidatar` (mensagem 422 inalterada: `"Já confirmou um estágio e não pode candidatar-se a outras vagas."`) e em `recomendadas` (`JA_CONFIRMOU`).

- [ ] **Step 1: Write failing tests:**
  - `PendenciasTest`:
    - `estagioNovoTemQuatroPendenciasMaisDocumentos`: os 5 textos, pela ordem.
    - `completoEValidadoSemPendencias`.
    - `atrasadoSoEmPreparacaoDepoisDoInicioComPendencias`: 3 casos.
  - `CriacaoEstagioTest`: `criaEmPreparacaoComOsDadosDaCandidatura` (estudante, vaga, empresa e candidatura copiados; histórico `CRIADO`).
  - `CandidaturaServiceRespostasTest.confirmarCriaEstagio`: `criacaoEstagio.criar(c)` é chamado depois de mudar o estado.
  - `CandidaturaServiceCandidatarTest.estagioInterrompidoPermiteCandidatar`: com `existsByEstudante_IdAndEstadoNot` a `false` e uma candidatura `CONFIRMADA`, não dá o erro de "já confirmou". Ajustar o teste antigo de "já confirmou" para usar o repositório de estágios.
  - `RecomendacaoServiceTest.estagioInterrompidoVoltaATerRecomendacoes`.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest='PendenciasTest,CriacaoEstagioTest,CandidaturaService*Test,RecomendacaoServiceTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement. No `confirmar`, chamar `criacaoEstagio.criar(c)` logo a seguir a `candidaturaRepository.save(c)`.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: tudo PASS.
- [ ] **Step 5:** Commit `feat(fase4): estágio criado ao confirmar; estágio interrompido liberta novas candidaturas`.

### Task 3: Acesso e consultas do estágio

**Files:**
- Create: `estagios/service/AcessoEstagio.java`, `estagios/service/ConsultaEstagioService.java`, `estagios/dto/EstagioResponse.java`, `estagios/dto/Ref.java`, `estagios/dto/HistoricoEstagioResponse.java`, `estagios/controller/EstagioController.java` (só os GET nesta tarefa).
- Test: `estagios/service/AcessoEstagioTest.java`, `estagios/service/ConsultaEstagioServiceTest.java`.

**Interfaces:**
- Produces:
  - `record Ref(Long id, String nome)`.
  - `record EstagioResponse(Long id, EstadoEstagio estado, Ref estudante, String numeroEstudante, Ref vaga, Ref empresa, Ref supervisor, Ref orientador, LocalDate dataInicio, LocalDate dataFim, LocalDate inicioEfetivo, Integer horasSemanais, List<DayOfWeek> diasTrabalho, boolean atrasado, List<String> pendencias, boolean pedidoInterrupcaoAberto, String motivoInterrupcao)`.
  - `AcessoEstagio`. Todos dão 404 `"Estágio não encontrado."` fora do alcance:
    - `Estagio paraLeitura(Long id, Authentication)`, por papel:
      - ESTUDANTE: o dono;
      - EMPRESA: `empresa` = a do autor;
      - SUPERVISOR: `supervisor.id` = autor;
      - ORIENTADOR: `orientador.id` = autor;
      - INSTITUICAO: a instituição do estudante = `contaService.instituicaoDoAutor`;
      - ADMIN: todos.
    - `Estagio doEstudante(Long id, Authentication)`
    - `Estagio daEmpresa(Long id, Authentication)`
    - `Estagio doSupervisor(Long id, Authentication)`
    - `Estagio doOrientador(Long id, Authentication)`
    - `Estagio daCoordenacao(Long id, Authentication)` (só INSTITUICAO)
    - As variantes de escrita usam `findByIdParaAtualizar`.
  - `ConsultaEstagioService`:
    - `Page<EstagioResponse> listar(Authentication, EstadoEstagio estado, boolean atrasado, Pageable)`: o âmbito vem do papel, como em `paraLeitura`;
    - `EstagioResponse meu(Authentication)`: o estágio mais recente do estudante, ou 404 `"Ainda não tem um estágio."`;
    - `EstagioResponse detalhe(Long, Authentication)`;
    - `List<HistoricoEstagioResponse> historico(Long, Authentication)`.
  - `GET /api/estagios`, `/meu`, `/{id}` e `/{id}/historico`, com `@PreAuthorize` para os 6 papéis (`/meu` só para ESTUDANTE).

- [ ] **Step 1: Write failing tests** (com `Fabrica`):
  - `AcessoEstagioTest`, um por papel: `estudanteVeSoOSeu`, `empresaVeOsDaSuaEmpresa`, `supervisorAnteriorDeixaDeVer`, `orientadorVeSoOsAtribuidos`, `coordenacaoDeOutraInstituicaoRecebe404`, `adminVeTodos`.
  - `ConsultaEstagioServiceTest`: `detalheTrazPendenciasEAtrasado`, `meuSemEstagioDa404`, `listarDaEmpresaPassaEmpresaIdAoRepositorio`.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest='AcessoEstagioTest,ConsultaEstagioServiceTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase4): consulta do estágio com acesso por perfil`.

### Task 4: Preparação e alterações

**Files:**
- Create: `estagios/service/EstagioService.java`, `estagios/dto/PreparacaoRequest.java`, `SupervisorRequest.java`, `DataFimRequest.java`, `OrientadorRequest.java`.
- Modify: `EstagioController` (`PUT /{id}/preparacao`, `PATCH /{id}/supervisor`, `PATCH /{id}/data-fim`, `PATCH /{id}/orientador`).
- Test: `estagios/service/EstagioServicePreparacaoTest.java`.

**Interfaces:**
- Produces: `EstagioService.preparar`, `trocarSupervisor`, `mudarDataFim` e `atribuirOrientador`, todos `(Long id, <Request>, Authentication) -> EstagioResponse`.
  - **`PreparacaoRequest(Long supervisorId, LocalDate dataInicio, LocalDate dataFim, Integer horasSemanais, List<DayOfWeek> diasTrabalho)`:** todos `@NotNull`; `@Min(4) @Max(40)` nas horas; `@NotEmpty` nos dias.
  - **Mensagens 422:**
    - `"Só é possível preparar um estágio em preparação."`
    - `"O supervisor tem de ser um supervisor ativo da sua empresa."`
    - `"A data de fim tem de ser depois da data de início."`
    - `"O estágio não pode durar mais de 12 meses."`
    - `"A data de início não pode ser anterior à confirmação da candidatura."`
    - `"Os dias de trabalho não podem repetir-se."`
    - `"Esta alteração não é possível no estado atual do estágio."` (troca de supervisor ou data de fim fora de `EM_CURSO`; orientador em estado final)
    - `"A data de fim não pode ser anterior a hoje."`
    - `"O orientador tem de ser um orientador ativo da instituição do estudante."`
  - **Histórico:**
    - `PREPARADO` (origem `EMPRESA`);
    - `SUPERVISOR_TROCADO`, com `"Nome antigo → Nome novo"`;
    - `DATA_FIM_ALTERADA`, com `"2026-12-31 → 2027-01-31"`;
    - `ORIENTADOR_ATRIBUIDO` (origem `COORDENACAO`).

- [ ] **Step 1: Write failing tests**, um por regra acima:
  - `preparaComDadosValidos`
  - `supervisorDeOutraEmpresaRecusado`
  - `supervisorInativoRecusado`
  - `fimAntesDoInicio`
  - `maisDe12Meses` (início 2026-11-01, fim 2027-11-02 → recusado; 2027-11-01 → aceite)
  - `inicioAntesDaConfirmacao`
  - `diasRepetidos`
  - `prepararEmCursoRecusado`
  - `trocarSupervisorSoEmCurso`
  - `dataFimNoPassadoRecusada`
  - `orientadorDeOutraInstituicao`
  - `orientadorEmEstadoFinalRecusado`
  - `cadaAlteracaoFicaNoHistorico`
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest=EstagioServicePreparacaoTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase4): preparação do estágio, troca de supervisor, orientador e data de fim`.

### Task 5: Interrupção e pedidos

**Files:**
- Create: `estagios/service/InterrupcaoService.java`, `estagios/dto/MotivoRequest.java` (`@NotBlank @Size(min=10,max=1000) motivo`), `estagios/dto/RespostaRequest.java` (`@NotBlank @Size(min=5,max=1000) resposta`), `estagios/dto/PedidoInterrupcaoResponse.java`, `estagios/controller/PedidoInterrupcaoController.java`.
- Modify: `EstagioController` (`POST /{id}/interromper`, `POST` e `GET /{id}/pedidos-interrupcao`).
- Test: `estagios/service/InterrupcaoServiceTest.java`.

**Interfaces:**
- Produces:
  - `InterrupcaoService.interromper(Long, MotivoRequest, Authentication) -> EstagioResponse` (coordenação). Se houver pedido aberto, passa a `ACEITE` com a resposta `"Interrompido pela coordenação."`.
  - `pedir(Long, MotivoRequest, Authentication) -> PedidoInterrupcaoResponse` (estudante ou empresa). Origem `ESTUDANTE` ou `EMPRESA`; histórico `PEDIDO_INTERRUPCAO`.
  - `pedidos(Long, Authentication) -> List<PedidoInterrupcaoResponse>` (leitura).
  - `aceitar(Long pedidoId, RespostaRequest /*opcional*/, Authentication)`, `recusar(Long pedidoId, RespostaRequest, Authentication)` (coordenação): `POST /api/pedidos-interrupcao/{id}/aceitar|recusar`.
  - **Mensagens:**
    - 409 `"Já existe um pedido de interrupção aberto para este estágio."`
    - 422 `"O estágio já terminou."` (estado final)
    - 422 `"Este pedido já foi respondido."`
    - 404 `"Pedido não encontrado."`

- [ ] **Step 1: Write failing tests:**
  - `coordenacaoInterrompeComMotivo`
  - `interromperAceitaPedidoAberto`
  - `estudantePedeEEmpresaNaoPodeTerSegundoAberto` (409)
  - `aceitarInterrompe`
  - `recusarExigeRespostaEMantemEstado`
  - `pedidoJaRespondido`
  - `naoSeInterrompeEstagioConcluido`
  - `supervisorNaoPodePedir` (404 pelo acesso)
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest=InterrupcaoServiceTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. Ao inserir, apanhar a `DataIntegrityViolationException` do índice único parcial e devolver o mesmo 409.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase4): interrupção e pedidos de interrupção`.

### Task 6: Início e conclusão automáticos

**Files:**
- Create: `estagios/service/TransicoesEstagio.java`, `estagios/service/TransicoesEstagioJob.java`.
- Test: `estagios/service/TransicoesEstagioTest.java`, `estagios/service/TransicoesEstagioJobTest.java`.

**Interfaces:**
- Produces:
  - `TransicoesEstagio.iniciarSePronto(Long id) -> boolean`, com `@Transactional(REQUIRES_NEW)`:
    - bloqueia a linha;
    - se estiver `EM_PREPARACAO`, `dataInicio ≤ hoje` e `Pendencias.de(...)` vazio: `EM_CURSO`, `inicioEfetivo = hoje` e histórico `INICIADO` (origem `SISTEMA`).
  - `concluirSeTerminado(Long id) -> boolean`, com `@Transactional(REQUIRES_NEW)`: `EM_CURSO` e `dataFim < hoje` → `CONCLUIDO` e histórico `CONCLUIDO`.
  - `TransicoesEstagioJob.executar()`:
    - `@Scheduled(cron = "${app.estagios.transicoes-cron:0 5 * * * *}", zone = "Africa/Luanda")`;
    - percorre `idsPorEstado(EM_PREPARACAO)` e `idsPorEstado(EM_CURSO)`;
    - cada id dentro de `try/catch`, com `log.warn` em caso de erro;
    - escreve no log quantos estágios iniciou e concluiu.

- [ ] **Step 1: Write failing tests:**
  - `TransicoesEstagioTest`:
    - `iniciaQuandoProntoNaData`
    - `naoIniciaComPendencias`
    - `naoIniciaAntesDaData`
    - `iniciaDepoisDaDataComInicioEfetivoHoje` (início em 2026-11-01, hoje 2026-11-05 → `inicioEfetivo` 2026-11-05)
    - `concluiNoDiaSeguinteAoFim` (fim em 2026-12-31: em 31/12 não conclui, em 01/01 conclui)
    - `ignoraEstadoErrado`
  - `TransicoesEstagioJobTest.erroNumNaoTravaOsOutros`.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest='TransicoesEstagio*Test'`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase4): início e conclusão automáticos do estágio`.

### Task 7: Registo diário

**Files:**
- Create: `estagios/service/RegistoService.java`, `estagios/dto/RegistoRequest.java`, `RegistoResponse.java`, `DevolucaoRequest.java`, `LoteRequest.java`, `estagios/controller/RegistoController.java`.
- Test: `estagios/service/RegistoServiceTest.java`.

**Interfaces:**
- Produces:
  - **`RegistoRequest(LocalDate data, String atividades, BigDecimal horas, List<Long> tarefaIds)`:**
    - `@NotNull` data;
    - `@NotBlank @Size(min=10,max=2000)` atividades;
    - `@NotNull @DecimalMin("0.5") @DecimalMax("12")` horas.
    - Num `PUT`, a data não muda: se vier diferente, é ignorada.
  - **`RegistoResponse(Long id, LocalDate data, String atividades, BigDecimal horas, EstadoRegisto estado, boolean noPrazo, boolean diaDeTrabalho, String comentarioDevolucao, Instant submetidoEm, Instant devolvidoEm, Instant validadoEm, Instant prazoCorrecao, List<Ref> tarefas)`**
  - **`RegistoService`:**
    - `criar(Long estagioId, RegistoRequest, Authentication)` (estudante)
    - `editar(Long registoId, RegistoRequest, Authentication)` (estudante; volta a `SUBMETIDO` se estava `DEVOLVIDO`)
    - `listar(Long estagioId, LocalDate de, LocalDate ate, EstadoRegisto estado, Pageable, Authentication)` (leitura, por data decrescente)
    - `validar(Long registoId, Authentication)` (supervisor)
    - `devolver(Long registoId, DevolucaoRequest(@NotBlank @Size(min=5,max=1000) comentario), Authentication)` (supervisor)
    - `validarLote(Long estagioId, LoteRequest(@NotEmpty @Size(max=100) List<Long> ids), Authentication) -> List<RegistoResponse>` (supervisor)
  - **Rotas:** `POST` e `GET /api/estagios/{id}/registos`, `PUT /api/registos/{id}`, `POST /api/registos/{id}/validar`, `POST /api/registos/{id}/devolver`, `POST /api/estagios/{id}/registos/validar-lote`.
  - **Mensagens:**
    - 422 `"O estágio não está em curso."` (criar com `EM_PREPARACAO` ou `INTERROMPIDO`; `CONCLUIDO` aceita dentro da janela e do prazo)
    - 422 `"A data está fora do período do estágio."`
    - 422 `"Não é possível registar dias futuros."`
    - 422 `"O prazo para registar este dia terminou."`
    - 422 `"Este dia está marcado como dia especial."`
    - 409 `"Já existe um registo para este dia."`
    - 422 `"As horas devem ser em meias horas."`
    - 422 `"Só pode ligar tarefas abertas deste estágio."`
    - 422 `"Um registo validado não pode ser alterado."`
    - 422 `"O prazo para corrigir este registo terminou."`
    - 422 `"Só é possível decidir registos submetidos."`
    - 422 `"Alguns registos não podem ser validados: " + ids`
    - 404 `"Registo não encontrado."`

- [ ] **Step 1: Write failing tests** (Clock fixo, hora de Luanda):
  - `registaDiaDeTrabalhoDentroDoPrazo`
  - `limiteDoPrazoAMeiaNoiteDeLuanda` (dia 10: aceita em `2026-11-13T22:59:00Z`, recusa em `2026-11-13T23:00:00Z`)
  - `diaFuturoRecusado`
  - `antesDoInicioEfetivoRecusado`
  - `depoisDoFimRecusado`
  - `sabadoAceiteComoExtra` (`diaDeTrabalho` falso)
  - `diaEspecialRecusado`
  - `dataRepetida409`
  - `horasNaoMultiplasDeMeiaHora`
  - `tarefaDeOutroEstagioRecusada`
  - `estagioConcluidoAceitaUltimosDiasNoPrazo`
  - `interrompidoRecusa`
  - `editarDevolvidoVoltaASubmetido`
  - `editarDevolvidoForaDoPrazoRecusado`
  - `validadoNaoSeEdita`
  - `devolverExigeComentario`
  - `loteTudoOuNada`
  - `supervisorValidaDepoisDeConcluido`
  - `outroSupervisorRecebe404`
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest=RegistoServiceTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. O 409 apanha também a violação do `unique(estagio_id, data)` numa corrida entre dois pedidos.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase4): registo diário com prazos, validação e devolução`.

### Task 8: Dias especiais

**Files:**
- Create: `estagios/service/DiaEspecialService.java`, `estagios/dto/DiaEspecialRequest.java` (`@NotNull data`, `@NotNull tipo`, `@Size(max=500) nota`), `DiaEspecialResponse.java`, `estagios/controller/DiaEspecialController.java`.
- Test: `estagios/service/DiaEspecialServiceTest.java`.

**Interfaces:**
- Produces:
  - `DiaEspecialService.marcar(Long estagioId, DiaEspecialRequest, Authentication)` (supervisor)
  - `listar(Long estagioId, Authentication)` (leitura)
  - `apagar(Long diaId, Authentication)` (supervisor)
  - **Rotas:** `GET` e `POST /api/estagios/{id}/dias-especiais`, `DELETE /api/dias-especiais/{id}`.
  - **Mensagens:**
    - 422 `"A data está fora do período do estágio."` (entre `inicioEfetivo` ou `dataInicio` e `dataFim`)
    - 409 `"Este dia já está marcado."`
    - 422 `"Este dia já tem um registo."`
    - 422 `"O estágio já terminou."`
    - 404 `"Dia especial não encontrado."`

- [ ] **Step 1: Write failing tests:**
  - `marcaFeriadoFuturo`
  - `foraDoPeriodoRecusado`
  - `diaRepetido409`
  - `diaComRegistoRecusado` (`SUBMETIDO` e `VALIDADO`)
  - `apagarEmEstagioTerminadoRecusado`
  - `orientadorNaoMarca` (404)
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest=DiaEspecialServiceTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase4): dias especiais marcados pelo supervisor`.

### Task 9: Tarefas com conclusão por silêncio

**Files:**
- Create: `estagios/service/TarefaService.java`, `estagios/dto/TarefaRequest.java` (`@NotBlank @Size(min=3,max=150) titulo`, `@Size(max=2000) descricao`, `@NotNull dataPrevista`), `TarefaResponse.java`, `TarefaDetalheResponse.java`, `estagios/controller/TarefaController.java`.
- Test: `estagios/service/TarefaServiceTest.java`.

**Interfaces:**
- Produces:
  - `TarefaResponse(Long id, String titulo, String descricao, LocalDate dataPrevista, EstadoTarefa estado, Instant concluidaEm, Ref concluidaPor, Boolean noPrazo, int reaberturas, Instant podeReabrirAte /*null se não se pode*/)`.
  - `TarefaDetalheResponse(TarefaResponse tarefa, List<RegistoResponse> registos, List<HistoricoTarefaResponse> historico)`.
  - **`TarefaService`:**
    - `criar(Long estagioId, TarefaRequest, Authentication)` (supervisor)
    - `editar(Long tarefaId, TarefaRequest, Authentication)` (supervisor, só `ABERTA`)
    - `listar(Long estagioId, EstadoTarefa, Authentication)`
    - `detalhe(Long tarefaId, Authentication)`
    - `concluir(Long tarefaId, Authentication)`: se for o estudante, `conclusaoPeloEstudante = true`; se for o supervisor, `false`. `noPrazo = concluidaEm ≤ fim do dia dataPrevista (Luanda)`.
    - `reabrir(Long tarefaId, MotivoCurtoRequest(@NotBlank @Size(min=5,max=1000) motivo), Authentication)` (supervisor): só se `CONCLUIDA && conclusaoPeloEstudante && agora < concluidaEm + prazoReabrirTarefaDias`. Volta a `ABERTA`, `reaberturas++`, limpa `concluidaEm`, `concluidaPor` e `noPrazo`.
    - `cancelar(Long tarefaId, MotivoCurtoRequest, Authentication)` (supervisor, só `ABERTA`).
    - Cada ação acrescenta uma linha a `HistoricoTarefa` (`CRIADA`, `CONCLUIDA`, `REABERTA`, `CANCELADA`, com o autor e o motivo).
  - **Rotas:** como na spec §10.
  - **Mensagens:**
    - 422 `"A data prevista não pode ser anterior a hoje."`
    - 422 `"Só é possível alterar tarefas abertas."`
    - 422 `"A tarefa não está aberta."`
    - 422 `"Só é possível reabrir tarefas concluídas pelo estudante há menos de 3 dias."`
    - 422 `"O estágio já terminou."` (criar, editar, concluir ou cancelar em estado final; reabrir continua possível dentro do prazo)
    - 404 `"Tarefa não encontrada."`

- [ ] **Step 1: Write failing tests:**
  - `estudanteConcluiEFicaConcluidaLogo`
  - `noPrazoAteAoFimDoDiaPrevistoEmLuanda`
  - `supervisorReabreDentroDe3Dias`
  - `reabrirDepoisDe3DiasRecusado`
  - `concluidaPeloSupervisorNaoSeReabre`
  - `reabertaEConcluidaDeNovoTemNovoPrazoEAcumulaReaberturas`
  - `cancelarSoAberta`
  - `editarSoAberta`
  - `dataPrevistaNoPassadoRecusada`
  - `estagioTerminadoRecusaCriarMasPermiteReabrir`
  - `outroEstudanteRecebe404`
  - `historicoTemCadaAcao`
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest=TarefaServiceTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase4): tarefas com conclusão por silêncio`.

### Task 10: Observações do orientador

**Files:**
- Create: `estagios/service/ObservacaoService.java`, `estagios/dto/ObservacaoRequest.java` (`@NotBlank @Size(min=3,max=2000) texto`, `Long registoId`), `ObservacaoResponse.java` (`id`, `Ref autor`, `registoId`, `texto`, `criadoEm`, `editadoEm`, `podeAlterarAte`), `estagios/controller/ObservacaoController.java`.
- Test: `estagios/service/ObservacaoServiceTest.java`.

**Interfaces:**
- Produces:
  - `ObservacaoService.criar(Long estagioId, ObservacaoRequest, Authentication)` (orientador atual; em qualquer estado)
  - `listar(Long estagioId, Long registoId /*opcional*/, Authentication)`
  - `editar(Long id, ObservacaoRequest, Authentication)` (o `registoId` não muda)
  - `apagar(Long id, Authentication)`
  - **Mensagens:**
    - 422 `"Só pode alterar as suas observações nas primeiras 24 horas."`
    - 404 `"Registo não encontrado."` (`registoId` de outro estágio)
    - 404 `"Observação não encontrada."`

- [ ] **Step 1: Write failing tests:**
  - `orientadorObservaEstagioERegisto`
  - `registoDeOutroEstagio404`
  - `editarAte24h` (às 23:59:59 aceita, às 24:00:00 recusa)
  - `outroOrientadorNaoEdita` (404)
  - `observaEstagioConcluido`
  - `estudanteLeObservacoes`
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest=ObservacaoServiceTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase4): observações do orientador`.

### Task 11: Resumo e indicadores

**Files:**
- Create: `estagios/service/ResumoEstagio.java` (classe pura), `estagios/dto/ResumoResponse.java`, `estagios/service/ResumoService.java`.
- Modify: `EstagioController` (`GET /{id}/resumo`).
- Test: `estagios/service/ResumoEstagioTest.java`, `estagios/service/ResumoServiceTest.java`.

**Interfaces:**
- Produces:
  - `ResumoEstagio.calcular(Dados d, LocalDate hoje, Instant agora, EstagiosProperties p) -> ResumoResponse`.
  - `record Dados(LocalDate inicioEfetivo, LocalDate dataFim, Set<DayOfWeek> diasTrabalho, int horasSemanais, List<RegistoDiario> registos, List<DiaEspecial> especiais, List<Tarefa> tarefas, long observacoes)`.
  - `ResumoResponse(int diasPrevistos, int diasComRegisto, int faltasJustificadas, int diasEmFalta, Double assiduidade, Double pontualidade, BigDecimal horasValidadas, BigDecimal horasSubmetidas, BigDecimal horasPrevistas, BigDecimal horasExtra, Registos registos, Tarefas tarefas, long observacoes)`:
    - `Registos(int submetidos, int validados, int devolvidos, int devolvidosNaoCorrigidos)`;
    - `Tarefas(int atribuidas, int concluidas, int concluidasNoPrazo, int canceladas, int abertasAtrasadas, int reaberturas)`.
    - Percentagens com 1 casa decimal.
  - **Regras exatas (spec §7):**
    - **Período:** de `inicioEfetivo` até `min(hoje, dataFim)`.
    - **`diasPrevistos`:** dias desse período em `diasTrabalho` e sem dia especial.
    - **Registo válido:** `SUBMETIDO`, `VALIDADO` ou `DEVOLVIDO` com `agora < devolvidoEm + prazoCorrecao`.
    - **`diasEmFalta`:** dias previstos sem registo válido e com `hoje > d + prazoRegistoDias`.
    - **`assiduidade`:** `diasComRegisto / (diasComRegisto + diasEmFalta)`; `null` se o denominador for 0.
    - **`horasPrevistas`:** `horasSemanais × (dias do período + 1) / 7`, com 1 casa decimal.
    - **`horasExtra`:** horas validadas em datas fora de `diasTrabalho`.
    - **Sem `inicioEfetivo`:** tudo a 0 e as percentagens a `null`.
  - `ResumoService.resumo(Long estagioId, Authentication)` usa `paraLeitura` e os repositórios.

- [ ] **Step 1: Write failing tests** `ResumoEstagioTest`. Cenário base: seg–sex, início segunda 2026-11-02, hoje quarta 2026-11-11.
  - `semanaEMeiaContasFechadas`: 8 dias de trabalho; feriado 2026-11-11 → 7 previstos; registos validados em 7 dias exceto 2026-11-05 → `diasEmFalta` 1 e `assiduidade` 85,7.
  - `diasAindaNoPrazoNaoSaoFalta`.
  - `faltaJustificadaNaoConta`.
  - `sabadoContaComoHorasExtra`.
  - `devolvidoExpiradoContaComoFaltaENaoCorrigido`.
  - `semInicioEfetivoTudoZero`.
  - `fimNoPassadoParaNaDataFim`.
  - `todosEspeciaisAssiduidadeNull`.
  - `tarefasContagens` (abertas atrasadas = `ABERTA` com `dataPrevista < hoje`; reaberturas somadas).
  - `ResumoServiceTest.supervisorDeOutroEstagio404`.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest='Resumo*Test'`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./mvnw -o test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(fase4): resumo e indicadores do estágio`.

### Task 12: e2e da Fase 4 e documentação

**Files:**
- Create:
  - `scripts/e2e-fase4.sh`: utilitários e arranque de `e2e-fase2.sh`; base `gestao_estagios_e2e_f4`; arranca com `--app.seguranca.limite-ip-por-minuto=1000 "--app.estagios.transicoes-cron=*/5 * * * * *"`;
  - `docs/api/estagios.md`.
- Modify:
  - `docs/api/README.md`, `docs/api/candidaturas.md` (a regra nova e a criação do estágio);
  - `docs/02`, `03` (módulo, V15, modelo de dados), `04` (fluxo do estágio, com diagrama de estados), `05` (`app.estagios`), `06` (e2e-fase4 e número de testes), `07` (estado da Fase 4; e o que fica para a 5);
  - o histórico em `docs/README.md`.

**Passos do e2e** (cada um com `passo`, código e condição):
1. **Preparação de contas:** admin, coordenação, tipos de documento, estudante A com documentos enviados e **não** validados, empresa X com uma vaga de 2 lugares e o supervisor S (`POST /api/empresas/me/supervisores`), orientador O (`POST /api/orientadores`).
2. **Candidatura confirmada:** A candidata-se, X aprova e A confirma. `GET /estagios/meu` dá `EM_PREPARACAO` com 5 pendências.
3. **Preparação incompleta:**
   - X prepara com `dataInicio` = hoje, `dataFim` = hoje + 60, 40 h, seg–sex;
   - a coordenação atribui O;
   - esperar 7 s → continua `EM_PREPARACAO`, com a pendência dos documentos.
4. **Início automático:** a coordenação valida os documentos de A (`POST /api/documentos/validar`); esperar 7 s → `EM_CURSO` e `inicioEfetivo` = hoje.
5. **Datas passadas por SQL:** `update estagio set inicio_efetivo = data_inicio - 14, data_inicio = data_inicio - 14 where id = …`, para permitir registos com datas passadas.
6. **Registos:**
   - A regista 3 dias de trabalho dentro do prazo (201);
   - um dia fora do prazo dá 422 com a mensagem;
   - a mesma data dá 409;
   - S devolve um com comentário; A corrige → `SUBMETIDO`;
   - S valida 2 em lote;
   - outro supervisor dá 404.
7. **Dia especial:** S marca um feriado num dia sem registo (201); A tenta registar nesse dia → 422.
8. **Tarefas:**
   - S cria uma tarefa; A liga-a a um registo;
   - A conclui → `CONCLUIDA`; S reabre → `ABERTA`, `reaberturas` = 1; A conclui de novo;
   - S cria outra tarefa e conclui-a ele próprio; reabrir essa dá 422.
9. **Observações:** O observa um registo (201); o estudante lê-a.
10. **Resumo:** `GET /estagios/{id}/resumo` dá números iguais aos esperados para os dados criados: dias com registo, horas validadas, tarefas concluídas 2, reaberturas 1, observações 1.
11. **Pedido de interrupção:** A pede → 201; um segundo pedido de X dá 409; a coordenação recusa com resposta.
12. **Conclusão:** `update estagio set data_fim = current_date - 1`; esperar 7 s → `CONCLUIDO`. Um registo do último dia ainda é aceite (prazo); um registo de ontem − 5 dá 422.
13. **Interrupção:**
    - estudante B: candidatura confirmada para o 2.º lugar, coordenação interrompe → `INTERROMPIDO`;
    - B candidata-se a outra vaga → 201 (regra nova);
    - A tenta candidatar-se → 422 `"Já confirmou um estágio e não pode candidatar-se a outras vagas."`.
14. **Acessos:** um ESTUDANTE a listar `/estagios` vê só o seu; a empresa Y vê 0; o ADMIN vê 2.

- [ ] **Step 1:** Write `scripts/e2e-fase4.sh`.
- [ ] **Step 2:** Run `bash scripts/e2e-fase4.sh`. Expected: `TODOS OS PASSOS OK`. Um defeito encontrado no código corrige-se por TDD, com um teste unitário a falhar primeiro.
- [ ] **Step 3:** Run `bash scripts/e2e-fase1.sh && bash scripts/e2e-fase2.sh && bash scripts/e2e-fase3.sh && bash scripts/e2e-seguranca.sh`. Expected: todos OK. A fase 2 confirma ofertas e passa agora a criar estágios; não deve mudar nenhum resultado.
- [ ] **Step 4:** Write the docs.
- [ ] **Step 5:** Commit `test(fase4): e2e do estágio; docs`.
