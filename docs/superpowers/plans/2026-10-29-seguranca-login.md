# Segurança do login — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Bloqueio por tentativas, limite por IP, senha de 12+ para ADMIN/INSTITUICAO e registo de acessos consultável pelo ADMIN.

**Architecture:** Novo pacote `seguranca/`. O contador de falhas fica numa tabela lida e escrita por JdbcTemplate; o registo de acessos é uma entidade JPA. As escritas usam `REQUIRES_NEW`, para ficarem gravadas mesmo quando o login responde com erro. O limite por IP é um filtro em memória dentro da cadeia do Spring Security. `AutenticacaoService` passa a usar estes componentes.

**Tech Stack:** Spring Boot 4.1.1, Java 21, Spring Security, JPA + JdbcTemplate, Flyway, JUnit 5 + Mockito + AssertJ, e2e em bash.

**Spec:** `docs/superpowers/specs/2026-10-29-seguranca-login-design.md`

## Global Constraints

- Migração `V14__seguranca_login.sql`. Maven sempre `./mvnw -o`.
- Configuração em `app.seguranca`:
  - `max-falhas-login: 5`
  - `bloqueio-minutos: 15`
  - `limite-ip-por-minuto: 20`
  - `senha-minima-gestao: 12`
  - `retencao-acessos-dias: 180`
  - `limpeza-acessos-cron: "0 0 3 * * *"`
- Mensagens exatas:
  - 401: `"Credencias inválidas ou conta indisponivel"` (sem alteração);
  - 429: `"Demasiadas tentativas. Tente novamente dentro de instantes."`;
  - 422: `"A senha deve ter pelo menos 12 caracteres para contas de administração e coordenação."`.
- Formato de erro `{"mensagem": "..."}` (`ErroApiHandler.MensagemErro`).
- Identificador normalizado = `trim().toLowerCase(Locale.ROOT)`. O tamanho da senha conta-se em code points.
- Usar o `Clock` do `AgendamentoConfig` para a hora (testável).
- Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Nunca adicionar `.env` nem `src/main/java/.../estudantes/entity/EstudanteIdioma.java` (alteração do utilizador).
- Trabalho na branch `seguranca-login`.

## Decisões do plano (refinam a spec)

- **Testes "de integração".** O projeto não tem testes JUnit com base de dados; a cobertura com a base faz-se pelos scripts e2e. As verificações de integração da spec ficam em `scripts/e2e-seguranca.sh`.
- **Limite por IP nos e2e antigos.** Os e2e das fases 1 a 3 arrancam com `--app.seguranca.limite-ip-por-minuto=1000`, porque fazem muitos logins seguidos.
- **Limpar o bloqueio ao repor a senha.** Apaga as chaves do email e do nº de estudante da conta, numa só instrução SQL.
- **Autor do `SENHA_REPOSTA`.** Vem do `SecurityContextHolder`. Se não houver autor (chamada do sistema), o identificador fica `"sistema"`.
- **Filtro do limite por IP.** É criado com `new` no `SecurityConfig`, não como `@Component`, para não ser registado duas vezes. Fica antes do `BearerTokenAuthenticationFilter`.

## Review Focus

1. **Login certo de conta ADMIN com senha curta antiga:** recebe `alteracaoSenhaObrigatoria: true` e a marcação fica gravada (a transação do login deixa de ser só de leitura).
2. **Erros dentro de `autenticar`:** a falha contada e o registo ficam gravados apesar do 401 (`REQUIRES_NEW`).
3. **Dois logins errados em simultâneo:** nenhum se perde na contagem (upsert atómico).
4. **Pedido sem `RequestContextHolder`** (job, teste): o registo grava com IP e navegador vazios, sem erro.
5. **User-Agent com mais de 300 caracteres ou IPv6:** é cortado ou cabe, sem erro na base.

---

### Task 1: Migração, configuração e registo de acessos

**Files:**
- Create: `src/main/resources/db/migration/V14__seguranca_login.sql`
- Create: `src/main/java/com/insutec/gestao_estagios/seguranca/SegurancaProperties.java`
- Create: `seguranca/acessos/EventoAcesso.java`, `RegistoAcesso.java`, `RegistoAcessoRepository.java`, `RegistoAcessosService.java`
- Modify: `src/main/resources/application.yaml` (bloco `app.seguranca`)
- Test: `src/test/java/com/insutec/gestao_estagios/seguranca/acessos/RegistoAcessosServiceTest.java`

**Interfaces:**
- Produces:
  - `enum EventoAcesso { LOGIN_SUCESSO, LOGIN_SENHA_ERRADA, LOGIN_IDENTIFICADOR_DESCONHECIDO, LOGIN_CONTA_INDISPONIVEL, LOGIN_BLOQUEADO, BLOQUEIO_ATIVADO, LIMITE_IP, SENHA_ALTERADA, SENHA_ALTERACAO_FALHADA, SENHA_REPOSTA }`
  - `SegurancaProperties` (`@ConfigurationProperties("app.seguranca")`, getters com os nomes acima: `getMaxFalhasLogin()`, `getBloqueioMinutos()`, `getLimiteIpPorMinuto()`, `getSenhaMinimaGestao()`, `getRetencaoAcessosDias()`)
  - `RegistoAcessosService`:
    - `void registar(EventoAcesso evento, Long usuarioId, String identificador)`: `@Transactional(propagation = REQUIRES_NEW)`; lê o IP e o User-Agent do `RequestContextHolder`, se houver pedido.
    - `void registar(EventoAcesso evento, Long usuarioId, String identificador, String ip, String userAgent)`: usado pelo filtro.
    - `int apagarAnteriores(Instant limite)`

**SQL:**
```sql
create table tentativa_login (
  identificador varchar(254) primary key,
  falhas int not null default 0,
  ultima_falha timestamptz not null,
  bloqueado_ate timestamptz
);
create table registo_acesso (
  id bigserial primary key,
  usuario_id bigint references usuario(id) on delete set null,
  identificador varchar(254),
  evento varchar(40) not null,
  ip varchar(45),
  user_agent varchar(300),
  criado_em timestamptz not null
);
create index idx_registo_acesso_criado on registo_acesso(criado_em desc);
create index idx_registo_acesso_usuario on registo_acesso(usuario_id);
```

A entidade `RegistoAcesso` guarda o `usuario_id` como `Long usuarioId` (sem associação) e o evento com `@Enumerated(STRING)`.

- [ ] **Step 1: Write failing tests** in `RegistoAcessosServiceTest` (repositório mock, `Clock` fixo, `RequestContextHolder` com um `MockHttpServletRequest` com remoteAddr `10.0.0.7` e User-Agent `"x".repeat(400)`):
  - `registaComIpENavegadorDoPedido`: o objeto guardado tem ip `10.0.0.7`, user agent com 300 caracteres e `criadoEm` igual ao instante do Clock.
  - `registaSemPedidoAtivo`: depois de `RequestContextHolder.resetRequestAttributes()`, guarda com ip e userAgent `null`, sem exceção.
  - `identificadorLongoECortado`: um identificador de 300 caracteres é guardado com 254.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest=RegistoAcessosServiceTest`. Expected: FAIL (não compila).
- [ ] **Step 3:** Implement the migration, the properties, the entity, the repository and the service, and add the `app.seguranca` block to `application.yaml` with the values from Global Constraints.
- [ ] **Step 4:** Run the same test. Expected: 3 PASS. Then `./mvnw -o -q test -Dtest=GestaoEstagiosApplicationTests`. Expected: PASS (a migração aplica-se e o `ddl validate` passa).
- [ ] **Step 5:** Commit `feat(seguranca): tabelas e registo de acessos`.

### Task 2: Contador de falhas e bloqueio

**Files:**
- Create: `seguranca/bloqueio/RepositorioTentativas.java` (JdbcTemplate)
- Create: `seguranca/bloqueio/ProtecaoLogin.java`
- Test: `src/test/java/com/insutec/gestao_estagios/seguranca/bloqueio/ProtecaoLoginTest.java`

**Interfaces:**
- Produces:
  - `RepositorioTentativas`:
    - `Optional<Instant> bloqueadoAte(String identificador)`
    - `int registarFalha(String identificador, Instant agora, Instant recomecarAntesDe)`: um `INSERT … ON CONFLICT DO UPDATE` que devolve `falhas`. Se `ultima_falha < recomecarAntesDe`, a contagem volta a 1.
    - `void bloquear(String identificador, Instant ate)`: grava `bloqueado_ate` e põe `falhas = 0`.
    - `void apagar(String identificador)`
    - `void apagarDaConta(Long usuarioId)`: apaga a chave do email (minúsculas) e a do nº de estudante (minúsculas) dessa conta.
  - `ProtecaoLogin` (`@Service`; todos os métodos que escrevem têm `REQUIRES_NEW`):
    - `boolean bloqueado(String identificador)`: verdadeiro se `bloqueadoAte` for depois de agora.
    - `boolean registarFalha(String identificador)`: verdadeiro se esta falha ativou o bloqueio.
    - `void limpar(String identificador)`
    - `void limparConta(Long usuarioId)`

- [ ] **Step 1: Write failing tests** (repositório mock, `Clock` fixo em `2026-10-29T10:00:00Z`, max 5, 15 min):
  - `quintaFalhaAtivaBloqueioDe15Minutos`: com `registarFalha` a devolver 5, o resultado é `true` e `bloquear(id, 10:15Z)` é chamado.
  - `quartaFalhaNaoBloqueia`: com 4, o resultado é `false` e não há bloqueio.
  - `falhaPassaJanelaDeRecomeco`: o 3.º argumento de `registarFalha` é `09:45Z`.
  - `bloqueadoSoAntesDoFim`: com `bloqueadoAte` em 10:05Z, dá `true`; em 09:59Z, `false`; vazio, `false`.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest=ProtecaoLoginTest`. Expected: FAIL (não compila).
- [ ] **Step 3:** Implement both classes. O SQL do upsert:
  ```sql
  insert into tentativa_login (identificador, falhas, ultima_falha) values (?, 1, ?)
  on conflict (identificador) do update set
    falhas = case when tentativa_login.ultima_falha < ? then 1 else tentativa_login.falhas + 1 end,
    ultima_falha = excluded.ultima_falha
  returning falhas
  ```
- [ ] **Step 4:** Run the test. Expected: 4 PASS.
- [ ] **Step 5:** Commit `feat(seguranca): contador de falhas e bloqueio por identificador`.

### Task 3: Login, troca e reposição de senha usam a proteção

**Files:**
- Modify: `identity/service/AutenticacaoService.java`
- Modify: `identity/service/ContaService.java` (`gerarNovaSenha`)
- Modify: `identity/controller/AutenticacaoController.java` (sem mudanças de assinatura)
- Test: `identity/service/AutenticacaoServiceTest.java`, `identity/service/ContaServiceTest.java`

**Interfaces:**
- Consumes: `ProtecaoLogin`, `RegistoAcessosService`, `SegurancaProperties`, `EventoAcesso` (Tasks 1–2).
- Produces: as assinaturas públicas de `autenticar(LoginRequest)` e `alterarSenha(Long, String, String)` não mudam.

**Fluxo de `autenticar`** (agora `@Transactional`, sem `readOnly`):
1. `chave = normalizar(identificador)`.
2. Se a chave estiver bloqueada: regista `LOGIN_BLOQUEADO` e responde 401.
3. Procura a conta como hoje.
4. **Conta não encontrada:** verifica a senha contra `HASH_FALSO`, que se calcula uma vez no construtor (`passwordEncoder.encode("senha-inexistente-…")`). Depois trata como falha `LOGIN_IDENTIFICADOR_DESCONHECIDO`.
5. **Senha errada:** falha `LOGIN_SENHA_ERRADA`, com o id da conta.
6. **Conta inativa ou bloqueada manualmente:** regista `LOGIN_CONTA_INDISPONIVEL` e responde 401, sem contar a falha.
7. **Sucesso:**
   - limpa a chave;
   - se a conta for ADMIN ou INSTITUICAO e a senha tiver menos de `senhaMinimaGestao` code points, marca `alteracaoSenhaObrigatoria = true` e grava;
   - regista `LOGIN_SUCESSO` e responde.

**Tratamento das falhas:** `protecaoLogin.registarFalha(chave)` → regista o evento → se a falha ativou o bloqueio, regista também `BLOQUEIO_ATIVADO` → responde 401.

**`alterarSenha`:**
- Senha atual errada: regista `SENHA_ALTERACAO_FALHADA` e mantém o 422 de hoje.
- Senha nova curta para ADMIN ou INSTITUICAO: responde 422 com a mensagem dos 12 caracteres. Esta verificação fica depois de confirmar a senha atual.
- Sucesso: regista `SENHA_ALTERADA`.

**`ContaService.gerarNovaSenha(alvo)`:** chama `protecaoLogin.limparConta(alvo.getId())` e regista `SENHA_REPOSTA`, com o alvo como `usuarioId` e o email do autor como identificador (`"sistema"` se não houver autor).

- [ ] **Step 1: Write failing tests**, novos ou adaptados (acrescentar `@Mock ProtecaoLogin`, `RegistoAcessosService` e um `SegurancaProperties` real):
  - `identificadorBloqueadoNaoVerificaSenha`: 401; `passwordEncoder.matches` nunca é chamado; regista `LOGIN_BLOQUEADO`.
  - `identificadorDesconhecidoVerificaHashFalsoEContaFalha`: `matches` é chamado com o hash falso; `registarFalha("ninguem@x.ao")`; regista `LOGIN_IDENTIFICADOR_DESCONHECIDO`.
  - `senhaErradaContaFalhaERegistaBloqueioQuandoAtiva`: com `registarFalha` a devolver `true`, regista `LOGIN_SENHA_ERRADA` e depois `BLOQUEIO_ATIVADO`.
  - `contaInativaComSenhaCertaNaoContaFalha`: 401; `registarFalha` nunca é chamado.
  - `contaInativaComSenhaErradaContaFalha`.
  - `loginCertoLimpaContador`: `limpar("aluno@insutec.ao")`; regista `LOGIN_SUCESSO`.
  - `adminComSenhaCurtaFicaObrigadoATrocar`: senha `"Curta#2026"` (10 caracteres) → `alteracaoSenhaObrigatoria()` verdadeiro e `save` chamado.
  - `estudanteComSenhaCurtaNaoEObrigado`.
  - `trocaParaSenhaCurtaRecusadaParaInstituicao`: 422 com a mensagem exata.
  - `trocaParaSenhaCurtaAceiteParaEstudante`.
  - `senhaAtualErradaRegistaFalhaDeAlteracao`.
  - Em `ContaServiceTest`: `reporSenhaLimpaBloqueioERegista`.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest='AutenticacaoServiceTest,ContaServiceTest'`. Expected: FAIL (os testes novos falham ou não compila).
- [ ] **Step 3:** Implement the flow above. Ajustar os construtores de quem usa `ContaService` nos testes que existem (`grep -rn "new ContaService(" src/test`).
- [ ] **Step 4:** Run `./mvnw -o -q test`. Expected: tudo PASS (≥ 332 + os novos).
- [ ] **Step 5:** Commit `feat(seguranca): login conta falhas, bloqueia e regista; 12 caracteres para gestão`.

### Task 4: Limite de pedidos por IP

**Files:**
- Create: `seguranca/limite/LimitadorPorIp.java` (classe pura)
- Create: `seguranca/limite/FiltroLimitePedidos.java` (`OncePerRequestFilter`)
- Modify: `config/SecurityConfig.java`
- Test: `src/test/java/com/insutec/gestao_estagios/seguranca/limite/LimitadorPorIpTest.java`, `FiltroLimitePedidosTest.java`

**Interfaces:**
- Produces:
  - `LimitadorPorIp(Clock relogio, int limitePorMinuto)`, com `Resultado tentar(String chave)` e `record Resultado(boolean permitido, long segundosEspera, boolean primeiraRecusa)`.
    - A janela é fixa, de 60 s, e começa no primeiro pedido.
    - Quando passaram 60 s desde a última limpeza, apaga as janelas expiradas (sem agendador).
    - Usa `ConcurrentHashMap`; cada janela é atualizada com `compute`.
  - `FiltroLimitePedidos(LimitadorPorIp, RegistoAcessosService, ObjectMapper)`:
    - só atua em `POST /api/auth/login` e `POST /api/auth/alterar-senha`;
    - a chave é `ip + "|" + caminho`;
    - quando recusa, responde 429 com `Retry-After` e o JSON `{"mensagem": "Demasiadas tentativas. Tente novamente dentro de instantes."}`;
    - na `primeiraRecusa`, regista `LIMITE_IP` (`usuarioId` vazio, identificador vazio, com o ip e o user agent).

- [ ] **Step 1: Write failing tests**:
  - `LimitadorPorIpTest` (Clock mutável, limite 20):
    - `vintePermitidosVigesimoPrimeiroRecusado`: 20× permitido; o 21.º recusado com `segundosEspera` 60 e `primeiraRecusa` verdadeiro; o 22.º com `primeiraRecusa` falso.
    - `esperaDiminuiComOTempo`: avança 45 s e recusa com espera 15.
    - `janelaNovaDepoisDe60s`: depois de +60 s, é permitido.
    - `chavesSeparadas`: `a|/login` cheio não afeta `b|/login` nem `a|/alterar`.
    - `limpaJanelasExpiradas`: depois de +120 s e de uma tentativa noutra chave, o número de entradas é 1 (expor `int tamanho()` com visibilidade de pacote).
  - `FiltroLimitePedidosTest` (`MockHttpServletRequest` e `MockFilterChain`, limite 1):
    - `rotaForaDoLimiteNaoConta`: `GET /api/vagas` passa sempre.
    - `segundoLoginRecebe429ComRetryAfterEJson`: estado 429, cabeçalho `Retry-After` = `"60"`, o corpo contém a mensagem exata e a cadeia não continua.
    - `registaLimiteIpSoNaPrimeiraRecusa`: com 3 pedidos, o registo é chamado uma vez com `LIMITE_IP`.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest='LimitadorPorIpTest,FiltroLimitePedidosTest'`. Expected: FAIL (não compila).
- [ ] **Step 3:** Implement both classes. No `SecurityConfig`, injetar `SegurancaProperties`, `Clock`, `RegistoAcessosService` e `ObjectMapper`, e fazer `http.addFilterBefore(new FiltroLimitePedidos(...), BearerTokenAuthenticationFilter.class)`.
- [ ] **Step 4:** Run `./mvnw -o -q test`. Expected: tudo PASS.
- [ ] **Step 5:** Commit `feat(seguranca): limite de pedidos por IP no login e na troca de senha`.

### Task 5: Consulta do registo pelo ADMIN e limpeza diária

**Files:**
- Create: `seguranca/acessos/RegistoAcessoResponse.java`
- Create: `seguranca/acessos/SegurancaController.java`
- Create: `seguranca/acessos/LimpezaAcessosJob.java`
- Modify: `RegistoAcessoRepository` (query de pesquisa), `RegistoAcessosService` (`pesquisar`)
- Test: `src/test/java/com/insutec/gestao_estagios/seguranca/acessos/RegistoAcessosServiceTest.java` (acrescentar), `LimpezaAcessosJobTest.java`

**Interfaces:**
- Produces:
  - `GET /api/seguranca/acessos`, com `@PreAuthorize("hasRole('ADMIN')")`:
    - parâmetros: `usuarioId`, `identificador`, `evento` (`EventoAcesso`; se for inválido, o handler responde 400), `ip`, `desde` e `ate` (`@DateTimeFormat(iso = DATE_TIME) OffsetDateTime`), e `Pageable`;
    - ordem fixa `criadoEm desc`; `size` limitado a 100.
  - `record RegistoAcessoResponse(Long id, Long usuarioId, String nomeUsuario, String identificador, EventoAcesso evento, String ip, String userAgent, Instant criadoEm)`.
  - `RegistoAcessosService.pesquisar(Long usuarioId, String identificador, EventoAcesso evento, String ip, Instant desde, Instant ate, Pageable)` devolve `Page<RegistoAcessoResponse>`.
    - O `nomeUsuario` vem de `left join Usuario u on u.id = r.usuarioId` na query.
    - Se `identificador` for vazio, não filtra; caso contrário, procura texto contido, sem distinguir maiúsculas.
  - `LimpezaAcessosJob.limpar()`: `@Scheduled(cron = "${app.seguranca.limpeza-acessos-cron}", zone = "Africa/Luanda")`; chama `apagarAnteriores(agora − retencaoAcessosDias)`.

- [ ] **Step 1: Write failing tests**:
  - `pesquisaLimitaTamanhoA100EOrdenaPorDataDesc`: com `PageRequest.of(0, 500)`, o repositório recebe `size` 100 e `Sort.by(DESC, "criadoEm")`.
  - `pesquisaSemIdentificadorPassaVazio`: `null` vira `""`.
  - `LimpezaAcessosJobTest.apagaMaisAntigosQue180Dias`: Clock em `2026-10-29T03:00Z` → `apagarAnteriores(2026-05-02T03:00Z)`.
- [ ] **Step 2:** Run `./mvnw -o -q test -Dtest='RegistoAcessosServiceTest,LimpezaAcessosJobTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement. A query JPQL segue o padrão `UsuarioRepository.pesquisar`, com parâmetros que podem ser `null`. Para não ter problemas de tipo no PostgreSQL com datas `null`, os `Instant` vazios são substituídos por `Instant.EPOCH` e `2999-01-01T00:00:00Z`.
- [ ] **Step 4:** Run `./mvnw -o -q test`. Expected: tudo PASS.
- [ ] **Step 5:** Commit `feat(seguranca): consulta do registo de acessos e limpeza diária`.

### Task 6: e2e, ajuste dos e2e antigos e documentação

**Files:**
- Create: `scripts/e2e-seguranca.sh`, com os mesmos utilitários e o mesmo arranque de `e2e-fase1.sh`, mais as opções `--app.seguranca.limite-ip-por-minuto=40 --app.seguranca.limpeza-acessos-cron="*/5 * * * * *"`.
- Modify: `scripts/e2e-fase1.sh`, `e2e-fase2.sh`, `e2e-fase3.sh` (acrescentar `--app.seguranca.limite-ip-por-minuto=1000` ao `java -jar`).
- Create: `docs/api/seguranca.md`
- Modify:
  - `docs/api/autenticacao.md`, `docs/api/README.md`;
  - `docs/02-tecnologias-e-decisoes.md`, `03-arquitetura.md`, `04-fluxos.md`;
  - `05-instalacao-e-configuracao.md` (`server.forward-headers-strategy: native` atrás de um proxy);
  - `07-estado-e-proximas-fases.md` (TOTP e rede INSUTEC como melhorias futuras);
  - o histórico no `README.md`.

**Passos do e2e:**
1. O admin entra e troca para `SenhaForte#2026`.
2. O admin cria a conta da coordenação. A coordenação tenta trocar para `Curta#2026`, que dá 422 com a mensagem; depois troca para `SenhaForte#2026`, que dá 200.
3. **Bloqueio de uma conta real:** 5 logins de `coord@insutec.ao` com senha errada dão 401; o 6.º, com a senha **certa**, dá 401.
4. **Bloqueio de um email inexistente:** `ninguem@insutec.ao` errado 5×; o 6.º também dá 401.
5. O admin repõe a senha da coordenação (`POST /api/usuarios/{id}/repor-senha`, ver `UsuarioController`). A coordenação entra logo com a senha temporária e recebe 200.
6. `GET /api/seguranca/acessos?evento=BLOQUEIO_ATIVADO` como admin: `totalElements == 2` e `ip` preenchido.
   - `?identificador=COORD`: há pelo menos um `LOGIN_SENHA_ERRADA`.
   - `?evento=XPTO`: 400.
   - A coordenação a consultar: 403.
7. **Limpeza:** com `psql`, inserir um registo com `criado_em = now() - interval '181 days'` e esperar 7 s; o registo deixa de existir.
8. **Limite por IP:** logins seguidos com identificadores `ip-N@x.ao` até aparecer o 429, num máximo de 41. Exige-se um 429 com `Retry-After` e um evento `LIMITE_IP` no registo.

- [ ] **Step 1:** Write `scripts/e2e-seguranca.sh`.
- [ ] **Step 2:** Run `bash scripts/e2e-seguranca.sh`. Expected: só linhas `OK` e saída 0. Se algum passo falhar e o defeito estiver no código, corrigir pelo TDD, com um teste unitário primeiro.
- [ ] **Step 3:** Change the old e2e scripts and run `bash scripts/e2e-fase1.sh && bash scripts/e2e-fase2.sh && bash scripts/e2e-fase3.sh`. Expected: tudo OK. O da fase 3 precisa do serviço Python, como antes.
- [ ] **Step 4:** Write the docs.
- [ ] **Step 5:** Commit `test(seguranca): e2e do bloqueio, registo e limite; docs`.
