# Fase 6 — Notificações: plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** avisos na aplicação (com SSE) para cada utilizador, email para os avisos importantes e para as credenciais, com a senha visível só quando o email falha.

**Architecture:** módulo `notificacao` novo. Os outros módulos publicam eventos curtos (só ids) com `ApplicationEventPublisher`; ouvintes `@TransactionalEventListener(AFTER_COMMIT)` + `@Transactional(REQUIRES_NEW)` leem os dados, gravam os avisos e entregam-nos pelo SSE depois do *commit*. Os emails dos avisos saem por uma fila na base (`email_estado`); as credenciais saem logo, no controller, depois de o serviço devolver.

**Tech Stack:** Spring Boot 4.1.1, Java 21, PostgreSQL, Flyway, JPA, `spring-boot-starter-mail` (Jakarta Mail/Angus), `SseEmitter`, JUnit 5 + Mockito + AssertJ, scripts e2e em bash.

**Spec:** `docs/superpowers/specs/2026-11-04-fase6-notificacoes-design.md`

## Global Constraints

- Migração nova: **V15** (`V15__notificacoes.sql`); nunca editar migrações aplicadas.
- Pacote base: `com.insutec.gestao_estagios`; módulo novo `notificacao` (pasta já existe, vazia).
- Textos e nomes em **português de Portugal/Angola**, como no resto do código.
- Fuso dos textos: `Africa/Luanda` (`RegrasVaga.LUANDA` já existe).
- Nunca escrever senhas no log; nunca comitar o `.env`.
- Email desligado quando `spring.mail.host` está vazio: nada sai, as respostas mantêm a senha (`credenciaisEnviadas: false`).
- Rotas `/api/notificacoes/**` só sobre os avisos do próprio; aviso de outro → **404**.
- SSE: `ping` a cada **25 s**, ligação no máximo **30 min**, até **5** ligações por utilizador (a 6.ª fecha a mais antiga).
- Fila: até **20** por ronda a cada **30 s**; novas tentativas após **1 min, 5 min, 30 min**; à 3.ª falha → `FALHOU`.
- Limpeza: avisos **lidos há mais de 90 dias**, de madrugada.
- `size` da lista até **50** (por omissão 20).
- Testes: `./mvnw -o test` (depois da Task 1 ter descarregado a dependência) e os scripts `scripts/e2e-*.sh`.
- Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Aviso de operação desfeita:** uma transação que falha depois de publicar o evento não pode gerar aviso nem email (ouvinte só em `AFTER_COMMIT`) — teste de integração na Task 9.
2. **Falha no ouvinte não estraga a operação:** uma exceção dentro de um ouvinte (por exemplo um id que já não existe) é apanhada e registada; o pedido original responde 2xx — teste unitário por ouvinte (`ouvinteEngoleErros`), Task 6.
3. **SSE e segurança assíncrona:** o despacho `ASYNC` do `SseEmitter` não pode dar 401/403 nem erro "response already committed" — permitir `DispatcherType.ASYNC` em `SecurityConfig` e verificar no e2e com `curl -N` (Task 3 e Task 9).
4. **Email desligado em testes e scripts:** com o Gmail configurado no `.env`, os 10 e2e e o `demo-dados.sh` continuam a ver a senha na resposta (`--spring.mail.host=`) — Task 5.
5. **Lotes:** validar 10 registos/documentos de um estudante gera **um** aviso, e "oferta a expirar" só uma vez por candidatura — testes nas Tasks 6 e 8.

---

### Task 1: Dependência, configuração, migração e entidade

**Files:**
- Modify: `pom.xml` (dependência `org.springframework.boot:spring-boot-starter-mail`)
- Modify: `src/main/resources/application.yaml` (bloco `spring.mail` e `app.email`)
- Create: `src/main/resources/db/migration/V15__notificacoes.sql`
- Create: `notificacao/entity/Notificacao.java`, `notificacao/entity/TipoNotificacao.java`, `notificacao/entity/EstadoEmail.java`
- Create: `notificacao/repository/NotificacaoRepository.java`
- Test: `src/test/java/.../notificacao/entity/TipoNotificacaoTest.java`

**Interfaces:**
- Produces:
  - `enum TipoNotificacao` com os 27 tipos da spec (Parte 2) e `boolean email()`. ★ = `true`: `ENTREVISTA_MARCADA, OFERTA_RECEBIDA, OFERTA_A_EXPIRAR, DOCUMENTO_REJEITADO, ESTAGIO_INICIADO, REGISTO_DEVOLVIDO, ESTAGIO_INTERROMPIDO, ESTAGIO_CONCLUIDO, NOTA_FECHADA, EXTERNO_RESPONDIDO`.
  - `enum EstadoEmail { NAO_APLICAVEL, PENDENTE, ENVIADO, FALHOU }`.
  - `Notificacao` (Lombok `@Getter @Setter`, como as outras entidades): `id, destinatario (Usuario, LAZY), tipo, titulo, mensagem, link, referencia, lidaEm, criadaEm, emailEstado, emailTentativas (short), emailProximaTentativa`.
  - `NotificacaoRepository extends JpaRepository<Notificacao, Long>`:
    - `Page<Notificacao> findByDestinatario_IdOrderByCriadaEmDescIdDesc(Long id, Pageable p)`
    - `Page<Notificacao> findByDestinatario_IdAndLidaEmIsNullOrderByCriadaEmDescIdDesc(Long id, Pageable p)`
    - `long countByDestinatario_IdAndLidaEmIsNull(Long id)`
    - `Optional<Notificacao> findByIdAndDestinatario_Id(Long id, Long destinatarioId)`
    - `@Modifying int marcarTodasLidas(Long destinatarioId, Instant agora)` (JPQL `update … set lidaEm = :agora where destinatario.id = :id and lidaEm is null`)
    - `List<Notificacao> pendentesDeEmail(Instant agora, Pageable p)` (JPQL: `emailEstado = PENDENTE and emailProximaTentativa <= :agora order by emailProximaTentativa`, com `join fetch destinatario`)
    - `boolean existsByDestinatario_IdAndTipoAndReferencia(Long id, TipoNotificacao tipo, String referencia)`
    - `@Modifying int apagarLidasAntesDe(Instant limite)`

- [ ] **Step 1: descarregar a dependência** — acrescentar `spring-boot-starter-mail` (sem versão, vem do *parent*) e correr `./mvnw -q dependency:resolve` (**com** internet, sem `-o`). Expected: termina sem erro; `ls ~/.m2/repository/org/springframework/boot/spring-boot-starter-mail` mostra a versão 4.1.1.
- [ ] **Step 2: configuração** em `application.yaml`:
  ```yaml
  spring:
    mail:
      host: ${MAIL_HOST:}
      port: ${MAIL_PORT:587}
      username: ${MAIL_USERNAME:}
      password: ${MAIL_PASSWORD:}
      properties:
        mail.smtp.auth: true
        mail.smtp.starttls.enable: true
        mail.smtp.starttls.required: true
        mail.smtp.connectiontimeout: 10000
        mail.smtp.timeout: 10000
        mail.smtp.writetimeout: 10000
  app:
    email:
      remetente: ${APP_EMAIL_REMETENTE:}   # vazio = spring.mail.username
  ```
  Acrescentar as mesmas chaves (sem valores) ao `.env.example` se existir.
- [ ] **Step 3: teste que falha** `TipoNotificacaoTest.soOsImportantesVaoPorEmail`: o conjunto dos tipos com `email() == true` é exatamente os 10 acima, e `TipoNotificacao.values().length == 27`. Run: `./mvnw -o -q test -Dtest=TipoNotificacaoTest` → FAIL (classe não existe).
- [ ] **Step 4: migração V15** — tabela `notificacao` com as colunas da spec (Parte 1, incluindo `referencia varchar(60)`), `email_estado varchar(20) not null default 'NAO_APLICAVEL'`, `email_tentativas smallint not null default 0`, FK `destinatario_id → usuario(id) on delete cascade`; índices `ix_notificacao_destinatario (destinatario_id, lida_em, criada_em desc)` e `ix_notificacao_fila (email_proxima_tentativa) where email_estado = 'PENDENTE'`. Entidade com `email_tentativas` mapeado como `short` (lição das fases anteriores: `smallint` ↔ `short`).
- [ ] **Step 5: enum, entidade, repositório.** Run: `./mvnw -o -q test -Dtest=TipoNotificacaoTest,GestaoEstagiosApplicationTests` → PASS (o contexto arranca com `ddl-auto: validate`; sem `MAIL_HOST` não há `JavaMailSender`).
- [ ] **Step 6: commit** `feat(notificacao): tabela, entidade e dependência de email`.

### Task 2: Serviço de avisos e rotas (sem SSE)

**Files:**
- Create: `notificacao/service/Aviso.java`, `notificacao/service/NotificacaoService.java`
- Create: `notificacao/dto/NotificacaoResponse.java`, `notificacao/dto/ContagemResponse.java`
- Create: `notificacao/controller/NotificacaoController.java`
- Modify: `identity/repository/UsuarioRepository.java`
- Test: `notificacao/service/NotificacaoServiceTest.java`

**Interfaces:**
- Consumes: Task 1.
- Produces:
  - `record Aviso(Long destinatarioId, TipoNotificacao tipo, String titulo, String mensagem, String link, String referencia, boolean email)` com `static Aviso de(Long destinatarioId, TipoNotificacao tipo, String titulo, String mensagem, String link, String referencia)` (email = `tipo.email()`) e `Aviso semEmail()`.
  - `NotificacaoService`:
    - `void notificar(List<Aviso> avisos, Long autorId)` (`@Transactional`): retira os de `destinatarioId == autorId` e os `null`, guarda um por destinatário+tipo+referência (repetidos na mesma chamada contam uma vez), `emailEstado = PENDENTE` e `emailProximaTentativa = agora` se `aviso.email()` **e** a conta está ativa, senão `NAO_APLICAVEL`; depois do *commit* chama `CanalTempoReal.enviar(destinatarioId, NotificacaoResponse)` (Task 3; nesta task, interface vazia criada já com o nome final).
    - `Page<NotificacaoResponse> listar(Long usuarioId, boolean apenasNaoLidas, Pageable p)`
    - `long contarNaoLidas(Long usuarioId)`
    - `void marcarLida(Long usuarioId, Long id)` → `RecursoNaoEncontradoException("Notificação não encontrada.")` se não for dele
    - `void marcarTodasLidas(Long usuarioId)`
  - `record NotificacaoResponse(Long id, TipoNotificacao tipo, String titulo, String mensagem, String link, boolean lida, Instant criadaEm)` com `static de(Notificacao)`.
  - `record ContagemResponse(long naoLidas)`.
  - `UsuarioRepository`: `List<Usuario> findByInstituicao_IdAndPapeis_NomeAndContaAtivaTrue(Long instituicaoId, String papel)` e `List<Usuario> findByPapeis_NomeAndContaAtivaTrue(String papel)`.
  - Controller `/api/notificacoes` (`isAuthenticated()`): `GET` (params `apenasNaoLidas=false`, `page=0`, `size=20`, máx. 50), `GET /contagem`, `PATCH /{id}/lida` → 204, `PATCH /lidas` → 204. O id do utilizador vem de `UsuarioAtual.id(authentication)`.

- [ ] **Step 1: testes que falham** em `NotificacaoServiceTest` (Mockito, `Clock` fixo, como os outros testes):
  - `quemFezAAcaoNaoRecebe` — avisos para 10 e 20 com autor 20 → só um `save`, destinatário 10.
  - `avisoImportanteFicaPendente` — `OFERTA_RECEBIDA` para conta ativa → `PENDENTE`, `emailProximaTentativa == agora`.
  - `contaDesativadaNaoRecebeEmail` — mesma coisa com `contaAtiva = false` → `NAO_APLICAVEL`, aviso gravado.
  - `avisoNormalSemEmail` — `TAREFA_NOVA` → `NAO_APLICAVEL`.
  - `repetidosNaMesmaChamadaContamUmaVez` — dois `Aviso` iguais → um `save`.
  - `marcarLidaDeOutroDa404` — `findByIdAndDestinatario_Id` vazio → `RecursoNaoEncontradoException`.
  - `listaLimitaTamanhoA50` — no controller ou serviço, `size=200` → `Pageable` com 50.
  Run: `./mvnw -o -q test -Dtest=NotificacaoServiceTest` → FAIL (compilação).
- [ ] **Step 2: implementar** serviço, DTOs, controller e consultas do repositório de utilizadores. O envio ao canal depois do *commit* usa `TransactionSynchronizationManager.registerSynchronization` (se não houver sincronização ativa, envia logo).
- [ ] **Step 3:** Run: `./mvnw -o -q test -Dtest=NotificacaoServiceTest` → PASS.
- [ ] **Step 4: commit** `feat(notificacao): serviço e rotas dos avisos`.

### Task 3: Tempo real (SSE)

**Files:**
- Create/complete: `notificacao/service/CanalTempoReal.java`
- Modify: `notificacao/controller/NotificacaoController.java` (rota `/stream`)
- Modify: `config/SecurityConfig.java` (`dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()`)
- Test: `notificacao/service/CanalTempoRealTest.java`

**Interfaces:**
- Produces: `CanalTempoReal`:
  - `SseEmitter ligar(Long usuarioId, long naoLidas)` — cria `SseEmitter(30 min)`, envia logo `event("contagem", ContagemResponse)`, regista em `ConcurrentHashMap<Long, Deque<SseEmitter>>`; se já houver 5, `complete()` na mais antiga; `onCompletion/onTimeout/onError` retiram-na.
  - `void enviar(Long usuarioId, NotificacaoResponse r)` — `event("notificacao", r)` a cada ligação; `IOException`/`IllegalStateException` → retira essa ligação.
  - `@Scheduled(fixedRate = 25000) void ping()` — `event("ping", "")` a todas.
  - `int ligacoes(Long usuarioId)` (para testes).
  - Construtor com `Duration duracao` opcional (por omissão 30 min) para os testes.
  - Rota `GET /api/notificacoes/stream` `produces = text/event-stream` → `canal.ligar(id, servico.contarNaoLidas(id))`.

- [ ] **Step 1: testes que falham** (`SseEmitter` subclassado nos testes ou espiado com Mockito):
  - `sextaLigacaoFechaAMaisAntiga` — 6 `ligar(1L, 0)` → `ligacoes(1L) == 5` e a primeira recebeu `complete()`.
  - `ligacaoQuebradaSaiDaLista` — uma ligação cujo `send` lança `IOException` → depois de `enviar`, `ligacoes == 0`; as de outros utilizadores ficam.
  - `pingChegaATodas` — duas ligações de utilizadores diferentes recebem `ping`.
  - `ligarEnviaContagem` — o primeiro evento é `contagem` com `naoLidas` dado.
  Run: `./mvnw -o -q test -Dtest=CanalTempoRealTest` → FAIL.
- [ ] **Step 2: implementar** o canal, a rota e o `DispatcherType.ASYNC` em `SecurityConfig`. Para os testes, extrair a criação do emitter para um método `protected SseEmitter novoEmitter()` que o teste sobrepõe.
- [ ] **Step 3:** Run: `./mvnw -o -q test -Dtest=CanalTempoRealTest,NotificacaoServiceTest` → PASS.
- [ ] **Step 4: verificação manual rápida** — arrancar numa base de teste (como os scripts e2e) e `curl -N -H "Authorization: Bearer $T" localhost:PORTA/api/notificacoes/stream` → vê `event:contagem` logo e `event:ping` em 25 s, sem erro no log. (O teste automático disto fica no e2e da Task 9.)
- [ ] **Step 5: commit** `feat(notificacao): entrega em tempo real por SSE`.

### Task 4: Envio de email, fila e limpeza

**Files:**
- Create: `notificacao/service/EnvioEmail.java`, `notificacao/service/ModeloEmail.java`, `notificacao/service/FilaEmailJob.java`, `notificacao/service/LimpezaNotificacoesJob.java`, `notificacao/EmailProperties.java`
- Test: `EnvioEmailTest.java`, `FilaEmailJobTest.java`, `ModeloEmailTest.java`, `LimpezaNotificacoesJobTest.java`

**Interfaces:**
- Produces:
  - `EmailProperties` (`@ConfigurationProperties("app.email")`): `remetente`.
  - `record Email(String para, String assunto, String texto, String html)`.
  - `ModeloEmail`: `Email aviso(Notificacao n)` (assunto = título; corpo com "Gestão de Estágios — INSUTEC", mensagem e botão para `app.frontend.url + link`; versão texto igual sem HTML; escapar HTML do título e da mensagem), `Email senhaTemporaria(String para, String nome, String senha)`, `Email conviteEmpresa(String para, String nomeEmpresa, String link, Instant expiraEm)`.
  - `EnvioEmail`: construtor com `ObjectProvider<JavaMailSender>` e `EmailProperties`; `boolean ligado()`; `boolean enviar(Email e)` → `false` (sem lançar) se desligado ou se `MailException`/`MessagingException`; log `warn` com destinatário e causa, **nunca** o corpo.
  - `FilaEmailJob.processar()` `@Scheduled(fixedDelayString = "${app.email.intervalo-ms:30000}")`: se `!ligado()` → todos os pendentes passam a `NAO_APLICAVEL`; senão até 20 `pendentesDeEmail(agora)`; sucesso → `ENVIADO`; falha → `tentativas+1`, próxima em `[1, 5, 30]` minutos conforme a tentativa; à 3.ª falha → `FALHOU`, `emailProximaTentativa = null`. Cada aviso na sua transação (`TransactionTemplate`), para uma falha não desfazer as outras.
  - `LimpezaNotificacoesJob.limpar()` `@Scheduled(cron = "${app.notificacoes.limpeza-cron:0 30 3 * * *}", zone = "Africa/Luanda")` → `apagarLidasAntesDe(agora − 90 dias)`.

- [ ] **Step 1: testes que falham:**
  - `EnvioEmailTest.desligadoNaoEnviaNemFalha` (provider vazio → `ligado() == false`, `enviar` → `false`); `falhaDoServidorDevolveFalse` (mock `JavaMailSender.send` lança `MailSendException`); `enviaComRemetenteConfigurado` (captura `MimeMessage`, `From` = remetente; remetente vazio → `spring.mail.username`).
  - `FilaEmailJobTest.sucessoMarcaEnviado`, `primeiraFalhaReagendaUmMinuto`, `segundaFalhaCincoMinutos`, `terceiraFalhaMarcaFalhou`, `desligadoLimpaAFila` (pendentes → `NAO_APLICAVEL`).
  - `ModeloEmailTest.botaoApontaParaFrontend` (html contém `http://localhost:4200/estudante/candidaturas`), `escapaHtml` (`<script>` no título aparece como `&lt;script&gt;`), `senhaApareceNoTextoENoHtml`.
  - `LimpezaNotificacoesJobTest.apagaLidasHaMaisDe90Dias` (limite passado ao repositório = agora − 90 dias).
  Run: `./mvnw -o -q test -Dtest='EnvioEmailTest,FilaEmailJobTest,ModeloEmailTest,LimpezaNotificacoesJobTest'` → FAIL.
- [ ] **Step 2: implementar.** `MimeMessageHelper(msg, true, "UTF-8")` com `setText(texto, html)`.
- [ ] **Step 3:** mesmo comando → PASS.
- [ ] **Step 4: commit** `feat(notificacao): envio de email com fila e tentativas`.

### Task 5: Credenciais por email

**Files:**
- Create: `notificacao/service/EntregaCredenciais.java`
- Modify: `identity/dto/ContaCriadaResponse.java`, `identity/dto/SenhaRepostaResponse.java`, `estudantes/dto/EstudanteRegistadoResponse.java`, `empresas/dto/EmpresaConviteResponse.java` (campo `boolean credenciaisEnviadas` no fim + método `entregue(boolean enviado)` que devolve cópia com a senha/o link `null` se `enviado`)
- Modify: `identity/controller/UsuarioController.java` (criar conta INSTITUICAO, repor senha), `supervisores/controller/SupervisorController.java` (criar, repor senha), `orientadores/controller/OrientadorController.java` (criar), `estudantes/controller/EstudanteController.java` (registar), `empresas/controller/EmpresaController.java` (aprovar, reenviar convite), e qualquer outro controller que devolva estes quatro DTOs (`grep -rn "ContaCriadaResponse\|SenhaRepostaResponse\|EstudanteRegistadoResponse\|EmpresaConviteResponse" src/main/java --include=*Controller.java`)
- Modify: `empresas/service/EmpresaService.java` (retirar `executarDepoisDoCommit`, que não é usado)
- Modify: os 10 `scripts/e2e-*.sh` e `scripts/demo-dados.sh` (`--spring.mail.host=` no arranque do `java -jar`)
- Test: `EntregaCredenciaisTest.java`, `identity/dto/ContaCriadaResponseTest.java` (ou vizinho, onde já houver testes de DTO)

**Interfaces:**
- Consumes: Task 4 (`EnvioEmail`, `ModeloEmail`).
- Produces: `EntregaCredenciais`: `boolean senha(String email, String nome, String senha)` e `boolean convite(String email, String nomeEmpresa, String link, Instant expiraEm)` — `false` se desligado ou falha.
- Para repor senha, o email e o nome vêm do utilizador alvo (`UsuarioRepository.findById` no controller, ou o serviço passa a devolver um `record SenhaReposta(Usuario alvo, String senha)` — escolher o que mexe menos; o DTO de resposta não muda além do campo novo).
- Os controllers deixam de ser chamados dentro de transação (verificar: nenhum tem `@Transactional`); o envio acontece depois de o serviço devolver.

- [ ] **Step 1: testes que falham:**
  - `EntregaCredenciaisTest.enviadoDevolveTrue`, `desligadoDevolveFalse`, `falhaDevolveFalse`.
  - `ContaCriadaResponseTest.entregueEscondeASenha` (`entregue(true)` → `senhaTemporaria == null`, `credenciaisEnviadas == true`), `naoEntregueMantemASenha`; o mesmo para `EmpresaConviteResponse` (`linkAtivacao`), `SenhaRepostaResponse` e `EstudanteRegistadoResponse`.
  Run: `./mvnw -o -q test -Dtest='EntregaCredenciaisTest,*ResponseTest'` → FAIL.
- [ ] **Step 2: implementar** a entrega e os DTOs; ligar os controllers; retirar o método morto; corrigir os testes existentes que constroem estes DTOs (acrescentar `false`).
- [ ] **Step 3:** `./mvnw -o -q test` → tudo verde (757 + novos). Expected: `BUILD SUCCESS`.
- [ ] **Step 4: scripts** — acrescentar `--spring.mail.host= \` à linha do `java -jar` de cada script; correr `scripts/e2e-fase1.sh` e `scripts/e2e-supervisor.sh`. Expected: 0 falhas (a senha continua na resposta).
- [ ] **Step 5: commit** `feat(notificacao): credenciais por email; senha na resposta só se o envio falhar`.

### Task 6: Avisos das candidaturas

**Files:**
- Create: `candidaturas/eventos/CandidaturaMudou.java`
- Modify: `candidaturas/service/CandidaturaService.java` (`candidatar`, `confirmar`, recusa/desistência), `candidaturas/service/SelecaoService.java` (`marcarEntrevista`, `aprovar`, `naoSelecionar`, `reprovar`), `candidaturas/service/EncerramentoCandidaturas.java` (só `expirar`)
- Create: `notificacao/ouvintes/AvisosCandidaturas.java`, `notificacao/service/LembreteOfertasJob.java`
- Modify: `candidaturas/repository/CandidaturaRepository.java` (consulta das ofertas a expirar)
- Test: `notificacao/ouvintes/AvisosCandidaturasTest.java`, `notificacao/service/LembreteOfertasJobTest.java`; acrescentar `verify(eventos).publishEvent(...)` aos testes existentes de `SelecaoService`/`CandidaturaService`/`EncerramentoCandidaturas` (um por método)

**Interfaces:**
- Produces:
  - `record CandidaturaMudou(Long candidaturaId, EstadoCandidatura estado, Long autorId)` (`autorId` null = sistema).
  - Os serviços recebem `ApplicationEventPublisher eventos` no construtor e publicam **depois** de cada `mudarPara` (e em `candidatar` com `SUBMETIDA` depois do `save`, para ter o id). Também em `marcarEntrevista` quando só reagenda (estado continua `EM_ENTREVISTA`).
  - `AvisosCandidaturas.aoMudar(CandidaturaMudou e)` com `@TransactionalEventListener` + `@Transactional(propagation = REQUIRES_NEW)`; todo o corpo dentro de `try/catch (RuntimeException)` com `log.error`.
  - `CandidaturaRepository`: `List<Candidatura> ofertasAExpirar(Instant agora, Instant limite)` (estado `APROVADA`, `prazoResposta` entre `agora` e `limite`, `join fetch` estudante.usuario e vaga).
  - `LembreteOfertasJob.lembrar()` `@Scheduled(cron = "${app.candidaturas.expiracao-cron}", zone = "Africa/Luanda")` → para cada oferta a expirar em 24 h sem aviso `OFERTA_A_EXPIRAR` com `referencia = "candidatura:<id>"`, notifica o estudante.

Mapa estado → aviso (destinatários: estudante = `c.getEstudante().getUsuario()`, empresa = `c.getVaga().getEmpresa().getUsuarioResponsavel()`; link do estudante `/estudante/candidaturas`, da empresa `/empresa/candidaturas`; referência `candidatura:<id>`):

| Estado | Tipo | Para | Título | Mensagem |
|---|---|---|---|---|
| `SUBMETIDA` | `CANDIDATURA_NOVA` | empresa | Nova candidatura | `<estudante> candidatou-se a «<vaga>».` |
| `EM_ENTREVISTA` | `ENTREVISTA_MARCADA` | estudante | Entrevista marcada | `Entrevista para «<vaga>» em <dd/MM/yyyy HH:mm>.` |
| `APROVADA` | `OFERTA_RECEBIDA` | estudante | Recebeu uma oferta | `A <empresa> aprovou-o para «<vaga>». Responda até <dd/MM/yyyy HH:mm>.` |
| `NAO_SELECIONADA`, `REPROVADA` | `CANDIDATURA_NAO_SELECIONADA` | estudante | Candidatura sem sucesso | `A candidatura a «<vaga>» não avançou.` |
| `EXPIRADA` | `OFERTA_EXPIRADA` | estudante e empresa | Oferta expirada | `O prazo de resposta da oferta para «<vaga>» terminou.` |
| `CONFIRMADA`, `RECUSADA`, `DESISTIU` | `OFERTA_RESPONDIDA` | empresa | Resposta do candidato | `<estudante> <confirmou a oferta / recusou a oferta / desistiu> de «<vaga>».` |
| outros | — | — | — | (ignorados) |
| lembrete | `OFERTA_A_EXPIRAR` | estudante | A oferta expira em breve | `A oferta para «<vaga>» expira a <dd/MM/yyyy HH:mm>.` |

- [ ] **Step 1: testes que falham:**
  - `AvisosCandidaturasTest` (repositório e `NotificacaoService` em mock; captor de `List<Aviso>`): um teste por linha da tabela (tipo, destinatário, que a mensagem contém o nome da vaga); `estadosForaDoCatalogoIgnorados` (`RETIRADA` → nenhum `notificar`); `ouvinteEngoleErros` (`findById` lança → nenhuma exceção sai); `autorEPassadoAoServico` (o `autorId` do evento chega a `notificar`).
  - `LembreteOfertasJobTest.lembraUmaVez` (com `exists…` falso → notifica; verdadeiro → não), `foraDaJanelaNaoLembra` (o job pede `agora` e `agora + 24 h`).
  - Nos testes existentes: `SelecaoServiceAprovarTest.aprovarPublicaEvento` (`verify(eventos).publishEvent(new CandidaturaMudou(1L, APROVADA, 20L))`) e equivalentes para entrevista, candidatar, confirmar, recusar, desistir, expirar.
  Run: `./mvnw -o -q test -Dtest='AvisosCandidaturasTest,LembreteOfertasJobTest,SelecaoService*,CandidaturaService*,EncerramentoCandidaturasTest,ExpiracaoOfertasJobTest'` → FAIL.
- [ ] **Step 2: implementar** evento, publicação, ouvinte, consulta e job; passar `mock(ApplicationEventPublisher.class)` nos construtores dos testes existentes.
- [ ] **Step 3:** mesmo comando → PASS; depois `./mvnw -o -q test` → verde.
- [ ] **Step 4: commit** `feat(notificacao): avisos das candidaturas`.

### Task 7: Avisos do estágio

**Files:**
- Create: `estagios/eventos/EstagioRegistado.java`, `estagios/eventos/TarefaAtribuida.java`, `estagios/eventos/RegistoAvaliado.java`
- Modify: `estagios/service/HistoricoEstagios.java` (publica `EstagioRegistado` em cada `registar`), `estagios/service/TarefaService.java` (`criar`, `reabrir`), `estagios/service/RegistoService.java` (`devolver`, `marcarFalta`)
- Create: `notificacao/ouvintes/AvisosEstagio.java`
- Test: `notificacao/ouvintes/AvisosEstagioTest.java`; `verify(eventos)` em `TarefaServiceTest`, `RegistoServiceTest` e num teste novo `estagios/service/HistoricoEstagiosTest.java`

**Interfaces:**
- Produces:
  - `record EstagioRegistado(Long estagioId, EventoEstagio evento, Long autorId, String detalhe)`
  - `record TarefaAtribuida(Long tarefaId, boolean reaberta, Long autorId)`
  - `record RegistoAvaliado(Long registoId, boolean falta, Long autorId)` (`falta = false` → devolvido)
  - `AvisosEstagio.aoRegistar(EstagioRegistado)`, `aoAtribuirTarefa(TarefaAtribuida)`, `aoAvaliarRegisto(RegistoAvaliado)` — mesmo padrão do ouvinte da Task 6.
- Destinatários: estudante = `estagio.getEstudante().getUsuario()`; supervisor = `estagio.getSupervisor().getUsuario()` (pode ser null); orientador = `estagio.getOrientador().getUsuario()` (pode ser null); coordenação = `findByInstituicao_IdAndPapeis_NomeAndContaAtivaTrue(instituicaoDoEstudante, "INSTITUICAO")`. Links: estudante `/estudante/estagio`, orientador `/orientador/estagios/<id>`, supervisor `/supervisor/estagios/<id>`, coordenação `/coordenacao`. Referência `estagio:<id>` (tarefas `tarefa:<id>`, registos `registo:<id>`).

| Origem | Tipo | Para | Título | Mensagem |
|---|---|---|---|---|
| `INICIADO` | `ESTAGIO_INICIADO` | estudante, supervisor, orientador | Estágio iniciado | `O estágio de <estudante> na <empresa> começou hoje.` |
| `ORIENTADOR_ATRIBUIDO` | `ORIENTADOR_ATRIBUIDO` | orientador | Novo estágio para orientar | `Foi atribuído como orientador do estágio de <estudante> na <empresa>.` |
| `SUPERVISOR_TROCADO` | `SUPERVISOR_ATRIBUIDO` | supervisor | Novo estágio para supervisionar | `Passou a supervisionar o estágio de <estudante>.` |
| `HORARIO_ALTERADO`, `DATA_FIM_ALTERADA` | `ESTAGIO_ALTERADO` | estudante | Estágio alterado | `O horário do seu estágio foi alterado.` / `A data de fim do seu estágio passou para <dd/MM/yyyy>.` |
| `PEDIDO_INTERRUPCAO` | `INTERRUPCAO_PEDIDA` | coordenação | Pedido de interrupção | `Pedido de interrupção do estágio de <estudante>.` |
| `PEDIDO_RECUSADO` | `INTERRUPCAO_RESPONDIDA` | quem pediu (último pedido do estágio) | Pedido de interrupção recusado | `O pedido de interrupção do estágio de <estudante> foi recusado.` |
| `INTERROMPIDO` | `ESTAGIO_INTERROMPIDO` | estudante; e `INTERRUPCAO_RESPONDIDA` («…foi aceite.») para quem pediu, se não for o estudante | Estágio interrompido | `O seu estágio na <empresa> foi interrompido.` |
| `CONCLUIDO` | `ESTAGIO_CONCLUIDO` | estudante (email); orientador (`semEmail()`) | Estágio concluído | `O estágio de <estudante> na <empresa> terminou.` |
| outros eventos | — | — | — | (ignorados) |
| `TarefaAtribuida` | `TAREFA_NOVA` | estudante | Nova tarefa / Tarefa reaberta | `«<título da tarefa>»` |
| `RegistoAvaliado(falta=false)` | `REGISTO_DEVOLVIDO` | estudante | Registo devolvido | `O registo de <dd/MM/yyyy> foi devolvido: <motivo, até 200 car.>` |
| `RegistoAvaliado(falta=true)` | `FALTA_MARCADA` | estudante | Falta marcada | `Foi marcada falta no dia <dd/MM/yyyy>.` |

- [ ] **Step 1: testes que falham:** um por linha da tabela em `AvisosEstagioTest`; `semSupervisorNemOrientadorSoAvisaOEstudante` (INICIADO com supervisor e orientador null); `concluidoOrientadorSemEmail`; `interrompidoPorPedidoDoEstudanteNaoDuplica`; `eventosForaDoCatalogoIgnorados` (`CRIADO`, `PREPARADO`); `ouvinteEngoleErros`. `HistoricoEstagiosTest.registarPublicaEvento`; `TarefaServiceTest.criarPublicaEvento`, `reabrirPublicaEvento`; `RegistoServiceTest.devolverPublicaEvento`, `marcarFaltaPublicaEvento`.
  Run: `./mvnw -o -q test -Dtest='AvisosEstagioTest,HistoricoEstagiosTest,TarefaServiceTest,RegistoServiceTest'` → FAIL.
- [ ] **Step 2: implementar;** passar `mock(ApplicationEventPublisher.class)` aos construtores dos testes existentes de `HistoricoEstagios` (é construído em vários testes como colaborador — usar `grep -rn "new HistoricoEstagios(" src/test`).
- [ ] **Step 3:** mesmo comando → PASS; `./mvnw -o -q test` → verde.
- [ ] **Step 4: commit** `feat(notificacao): avisos do estágio`.

### Task 8: Avisos de avaliação, documentos, empresas e estágio externo

**Files:**
- Create: `avaliacao/eventos/AvaliacaoRegistada.java`, `documentos/eventos/DocumentosAvaliados.java`, `empresas/eventos/EmpresaRegistada.java`, `externos/eventos/PedidoExternoMudou.java`
- Modify: `avaliacao/service/HistoricoAvaliacoes.java` (publica em cada `registar`), `avaliacao/service/RelatorioService.java` (`comentarIntercalar` publica `AvaliacaoRegistada(…, "INTERCALAR_COMENTADO", …)`, pois não escreve histórico), `documentos/service/ValidacaoDocumentoService.java` (`validarLote`, `rejeitar`), `empresas/service/EmpresaService.java` (`registarEmpresa`), `externos/service/PedidoExternoService.java` (`criar`), `externos/service/AprovacaoExternoService.java` (`aprovar`, `rejeitar`)
- Create: `notificacao/ouvintes/AvisosAvaliacao.java`, `notificacao/ouvintes/AvisosGerais.java`
- Test: `AvisosAvaliacaoTest.java`, `AvisosGeraisTest.java`; `verify(eventos)` nos testes existentes de cada serviço alterado

**Interfaces:**
- Produces:
  - `record AvaliacaoRegistada(Long avaliacaoId, String evento, Long autorId, String detalhe)`
  - `record DocumentosAvaliados(List<Long> documentoIds, boolean validados, Long autorId)` (`rejeitar` publica uma lista com um id)
  - `record EmpresaRegistada(Long empresaId)`
  - `record PedidoExternoMudou(Long pedidoId, Long autorId)` (o ouvinte lê o estado)

| Origem | Tipo | Para | Título | Mensagem / link |
|---|---|---|---|---|
| `FICHA_SUBMETIDA` | `FICHA_SUBMETIDA` | orientador | Ficha da empresa submetida | `A ficha de avaliação de <estudante> foi submetida.` · `/orientador/estagios/<id>` |
| `RELATORIO_ENTREGUE` com `detalhe` a começar por `FINAL` | `RELATORIO_ENTREGUE` | orientador | Relatório final entregue | `<estudante> entregou o relatório final.` · `/orientador/estagios/<id>` |
| `INTERCALAR_COMENTADO` | `RELATORIO_COMENTADO` | estudante | Comentário no relatório | `O orientador comentou o seu relatório intercalar.` · `/estudante/estagio` |
| `FECHADA` | `NOTA_FECHADA` | estudante | Nota final disponível | `A nota final do seu estágio já está disponível.` · `/estudante/estagio` |
| `DocumentosAvaliados(validados=true)` | `DOCUMENTO_VALIDADO` | cada estudante (um aviso por estudante) | Documentos validados | `<n> documento(s) validado(s).` · `/estudante/documentos` |
| `DocumentosAvaliados(validados=false)` | `DOCUMENTO_REJEITADO` | estudante | Documento rejeitado | `«<tipo>» foi rejeitado: <motivo, até 200 car.>` · `/estudante/documentos` |
| `EmpresaRegistada` | `EMPRESA_REGISTADA` | `findByPapeis_NomeAndContaAtivaTrue("ADMIN")` | Nova empresa registada | `<empresa> pediu registo e aguarda aprovação.` · `/inicio` |
| `PedidoExternoMudou`, estado `PENDENTE` | `EXTERNO_PEDIDO` | coordenação da instituição do estudante | Pedido de estágio externo | `<estudante> pediu aprovação de um estágio na <empresa>.` · `/coordenacao/estagios-externos` |
| estado `APROVADO` / `REJEITADO` | `EXTERNO_RESPONDIDO` | estudante | Estágio externo aprovado / rejeitado | `O seu pedido de estágio na <empresa> foi aprovado.` / `…foi rejeitado: <motivo>` · `/estudante/estagio-externo` |
| outros (`FICHA_ALTERADA`, `CLASSIFICACAO_GUARDADA`, `REABERTA`, relatório intercalar entregue, `CANCELADO`) | — | — | — | (ignorados) |

Referências: `avaliacao:<id>`, `documento:<id>` (o primeiro do lote), `empresa:<id>`, `externo:<id>`.

- [ ] **Step 1: testes que falham:** um por linha da tabela; `loteDeVariosEstudantesUmAvisoPorEstudante` (5 documentos de 2 estudantes → 2 avisos com "3 documento(s)" e "2 documento(s)"); `relatorioIntercalarEntregueIgnorado`; `ouvinteEngoleErros` em cada ouvinte; `verify(eventos).publishEvent(...)` nos serviços alterados.
  Run: `./mvnw -o -q test -Dtest='AvisosAvaliacaoTest,AvisosGeraisTest,HistoricoAvaliacoes*,RelatorioService*,ValidacaoDocumentoService*,EmpresaService*,PedidoExternoService*,AprovacaoExternoService*'` → FAIL.
- [ ] **Step 2: implementar.**
- [ ] **Step 3:** mesmo comando → PASS; `./mvnw -o -q test` → verde.
- [ ] **Step 4: commit** `feat(notificacao): avisos de avaliação, documentos, empresas e estágio externo`.

### Task 9: Integração e percurso e2e

**Files:**
- Create: `src/test/java/.../notificacao/AvisoDepoisDoCommitTest.java` (`@SpringBootTest` com a base do `.env`, como `LoginSemTransacaoAbertaTest`; sem admin inicial; limpa o que criar)
- Create: `scripts/e2e-fase6.sh` (base `gestao_estagios_e2e_fase6`, porta própria livre — ver as usadas pelos outros scripts — e `--spring.mail.host=`)

**Interfaces:**
- Consumes: Tasks 1–8.

- [ ] **Step 1: teste de integração que falha primeiro sem o `AFTER_COMMIT` correto** (escrever, correr, ver passar; depois trocar temporariamente para `@EventListener` para confirmar que `rollbackNaoGeraAviso` falha, e repor):
  - `commitGeraAviso` — `TransactionTemplate`: cria um utilizador e publica `EmpresaRegistada` de uma empresa criada no mesmo bloco → depois do bloco, há aviso `EMPRESA_REGISTADA` para um ADMIN criado no teste.
  - `rollbackNaoGeraAviso` — o mesmo, mas o bloco termina com `setRollbackOnly()` → nenhum aviso.
  Run: `./mvnw -o -q test -Dtest=AvisoDepoisDoCommitTest` → PASS.
- [ ] **Step 2: `scripts/e2e-fase6.sh`** — copiar o esqueleto (funções `pedido`, `json`, `campo`, `passo`, arranque, limpeza) e a preparação de `scripts/e2e-fase4.sh` até ao estágio iniciado; passos com `passo`:
  1. Contas criadas → `credenciaisEnviadas == False` e senha presente (email desligado).
  2. Candidatura → empresa tem `CANDIDATURA_NOVA` (`GET /notificacoes`).
  3. Entrevista → estudante tem `ENTREVISTA_MARCADA`; empresa **não** tem aviso da sua própria ação.
  4. Aprovar → `OFERTA_RECEBIDA`; confirmar → empresa `OFERTA_RESPONDIDA`.
  5. Estágio iniciado (forçar com o job/datas como no e2e-fase4) → estudante, supervisor e orientador com `ESTAGIO_INICIADO`.
  6. Registo devolvido → `REGISTO_DEVOLVIDO`.
  7. `GET /notificacoes/contagem` do estudante = número de não lidas; `PATCH /{id}/lida` → 204 e contagem −1; `PATCH /lidas` → 0.
  8. Estudante marca como lido um aviso da empresa → 404.
  9. `GET /notificacoes?size=200` → `size` da página 50.
  10. SSE: `timeout 3 curl -s -N -H "Authorization: Bearer $T" "$API/notificacoes/stream" > "$TMP/sse"` → contém `event:contagem`; com uma segunda ligação aberta em fundo, uma nova tarefa para o estudante faz aparecer `event:notificacao` e `TAREFA_NOVA` no ficheiro dessa ligação.
  11. `GET /notificacoes/stream` sem token → 401.
  12. Log da aplicação sem `ERROR` nem "response already committed".
  Run: `bash scripts/e2e-fase6.sh` → todas as linhas `OK`, 0 falhas.
- [ ] **Step 3: regressão** — correr os 10 e2e existentes (`for s in scripts/e2e-*.sh; do bash $s > /tmp/… ; done`, ver as linhas `FALHOU`) e `./mvnw -o -q test`. Expected: 0 falhas.
- [ ] **Step 4: commit** `test(notificacao): aviso só depois do commit e percurso e2e da Fase 6`.

### Task 10: Documentação

**Files:**
- Create: `docs/api/notificacoes.md` (rotas, formato de `NotificacaoResponse`, eventos SSE, catálogo de tipos, campo `credenciaisEnviadas`, configuração do Gmail com senha de aplicação, passo a passo)
- Modify: `docs/02-tecnologias-e-decisoes.md` (linha do serviço de email passa a decidida; as seis decisões da spec com as alternativas), `docs/03-*.md` (módulo `notificacao`, tabela `notificacao`), `docs/04-*.md` (explicação simples: como nasce um aviso, porque depois do *commit*, porque fila na base, porque SSE com `fetch`), `docs/07-estado-e-proximas-fases.md` (Fase 6 do backend feita; retirar "Sem envio de email", "Notificações das candidaturas", "Notificações do estágio" dos adiados; novas limitações: SSE numa só instância, ajuste do frontend pendente, limite do Gmail), `docs/01-visao-geral.md` (Fase 6 → feita no backend), o histórico de alterações (onde as outras fases o registam)
- Modify: `docs/api/*.md` dos quatro DTOs de credenciais (campo `credenciaisEnviadas`)

- [ ] **Step 1:** ler cada ficheiro **antes** de o escrever (lição do docs/07 esvaziado); editar com `Edit`.
- [ ] **Step 2:** `grep -n "Fase 6" docs/*.md` — nenhuma menção a "planeada"/"a decidir" sobre o email.
- [ ] **Step 3: commit** `docs: Fase 6 (notificações e email)`.
