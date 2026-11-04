# Área do ADMIN — plano do backend

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** dar ao backend o que a área do ADMIN precisa: resumo do painel, bloqueios em curso, emails falhados, campos novos em contas e empresas, criação e gestão segura de contas ADMIN e o link de redefinição de senha.

**Architecture:** acrescentos aos módulos existentes (`identity`, `empresas`, `seguranca`, `painel`, `notificacao`). Contagens por consultas agregadas (uma por tabela). O link de redefinição é uma tabela nova (V16) com o hash do token; o email sai pelo `EnvioEmail` da Fase 6.

**Tech Stack:** Spring Boot 4.1.1, Java 21, PostgreSQL, Flyway, JPA/JdbcTemplate, JUnit 5 + Mockito, scripts e2e em bash.

**Spec:** `../gestao-estagios-fd/docs/superpowers/specs/2026-11-04-area-admin-design.md` (Parte 1)

## Global Constraints

- Migração nova: **V16** (`V16__redefinicao_senha.sql`).
- Todas as rotas novas são **só ADMIN**, exceto `POST /api/auth/redefinir-senha` (pública, com o limite por IP).
- Séries: 7 posições (6 dias atrás … hoje, dias de **Africa/Luanda**) e 24 posições (horas das últimas 24 h, a mais antiga primeiro); sem dados = 0.
- "Falhas" = `LOGIN_SENHA_ERRADA`, `LOGIN_IDENTIFICADOR_DESCONHECIDO`, `LOGIN_CONTA_INDISPONIVEL`, `LOGIN_BLOQUEADO`.
- Link de redefinição: token aleatório de 32 bytes, só o **SHA-256 em hex** na base, validade **24 h**, uso único, um pedido novo anula os anteriores do mesmo alvo.
- Mensagens exatas (spec 1.5): `O email não está ligado: não é possível enviar o link de redefinição.` (422) · `Use "Alterar senha" para a sua própria conta.` (422) · `Não foi possível enviar o email. Tente mais tarde.` (502) · `Este link já não é válido. Peça outro a um administrador.` (400).
- Sem N+1: listas de contas resolvem `bloqueadaAte` e `ultimoAcesso` por lote de ids da página.
- Testes: `./mvnw -o test`; e2e com `--spring.mail.host=` como os outros.
- Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Corrida na desativação de ADMIN:** dois ADMIN a desativarem-se um ao outro ao mesmo tempo não podem deixar zero ADMIN ativos — teste de integração com duas threads na Task 3.
2. **Fuga do link:** o token nunca aparece em resposta, log nem registo de acessos; só o hash fica na base — asserções na Task 4.
3. **Dias de Luanda nas séries:** um evento às 23:30 UTC conta no dia seguinte de Luanda (UTC+1) — teste na Task 6.
4. **Identificador do bloqueio:** a tabela `tentativa_login` guarda o que foi escrito (email em minúsculas ou nº de estudante em minúsculas); `bloqueadaAte` e a lista de bloqueios encontram a conta pelos dois — testes nas Tasks 1 e 5.
5. **Reposição de ADMIN por quem não é ADMIN:** a coordenação continua a receber 403 ao tentar repor a senha de um ADMIN — teste na Task 4.

---

### Task 1: Contas — `bloqueadaAte` e `ultimoAcesso`

**Files:**
- Modify: `identity/dto/ContaResumoResponse.java` (campos novos + fábrica `de(Usuario, Instant bloqueadaAte, Instant ultimoAcesso)`; a `de(Usuario)` antiga passa `null, null`)
- Modify: `identity/service/GestaoContasService.java` (`listar` e `obter` preenchem os campos)
- Modify: `seguranca/bloqueio/RepositorioTentativas.java` (`Map<Long, Instant> bloqueiosDasContas(Collection<Long> ids, Instant agora)`)
- Modify: `seguranca/acessos/RegistoAcessoRepository.java` (`ultimosLogins(Collection<Long> ids)` → `List<Object[]> {usuarioId, max(criadoEm)}` com `evento = LOGIN_SUCESSO`)
- Test: `identity/service/GestaoContasServiceTest.java` (existente ou novo)

**Interfaces:**
- Produces: `ContaResumoResponse(Long id, String nomeCompleto, String email, Set<String> papeis, boolean contaAtiva, boolean alteracaoSenhaObrigatoria, Instant criadoEm, Instant bloqueadaAte, Instant ultimoAcesso)`.
- `bloqueiosDasContas`: SQL que junta `tentativa_login` (bloqueado_ate > agora) com `lower(usuario.email)` **e** `lower(estudante.numero_estudante)`; se as duas tiverem bloqueio, fica o mais tardio.

- [ ] **Step 1: testes que falham:** `listarPreencheBloqueioEUltimoAcesso` (mocks devolvem mapas para os ids da página → resposta com os valores); `listarFazUmaConsultaPorCampo` (`verify(repositorio, times(1)).bloqueiosDasContas(...)` para uma página de 3 contas); `contaSemBloqueioNemAcessoFicaNula`. Para o SQL: teste de integração `RepositorioTentativasIT.bloqueioPeloNumeroDeEstudante` (base do `.env`, cria e apaga as suas linhas) — bloqueio guardado como `inf2026a07` aparece para a conta do estudante com esse número.
  Run: `./mvnw -o -q test -Dtest='GestaoContasServiceTest,RepositorioTentativasIT'` → FAIL.
- [ ] **Step 2: implementar.** Corrigir os sítios que constroem `ContaResumoResponse` (procurar `ContaResumoResponse.de(` e `new ContaResumoResponse(`).
- [ ] **Step 3:** mesmo comando → PASS; `./mvnw -o -q test` → verde.
- [ ] **Step 4: commit** `feat(contas): bloqueio em curso e último acesso na lista de contas`.

### Task 2: Empresas — `contaPorAtivar` e `conviteExpiraEm`

**Files:**
- Modify: `empresas/dto/EmpresaResponse.java` (dois campos no fim)
- Modify: `empresas/service/EmpresaService.java` (`converterParaResponse`)
- Modify: `empresas/repository/ConviteEmpresaRepository.java` (`Optional<ConviteEmpresa> findByEmpresa_Id(Long)`; para listas, `List<ConviteEmpresa> findByEmpresa_IdIn(Collection<Long>)`)
- Test: `empresas/service/EmpresaServiceTest.java`

**Interfaces:**
- Produces: `EmpresaResponse(…, Instant atualizadoEm, boolean contaPorAtivar, Instant conviteExpiraEm)`; `contaPorAtivar = estado APROVADA && responsavel != null && responsavel.alteracaoSenhaObrigatoria`; `conviteExpiraEm = convite.dataExpiracao.toInstant()` ou `null`.
- As listagens paginadas usam `findByEmpresa_IdIn` uma vez por página (sem N+1).

- [ ] **Step 1: testes que falham:** `aprovadaSemSenhaDefinidaFicaPorAtivar`, `aprovadaComSenhaDefinidaNaoFicaPorAtivar`, `pendenteNaoFicaPorAtivar`, `conviteExpiraEmVemDoConvite`, `listaUsaUmaConsultaDeConvites`.
  Run: `./mvnw -o -q test -Dtest=EmpresaServiceTest` → FAIL.
- [ ] **Step 2: implementar.**
- [ ] **Step 3:** → PASS; `./mvnw -o -q test` → verde.
- [ ] **Step 4: commit** `feat(empresas): conta por ativar e validade do convite`.

### Task 3: Criar ADMIN e desativação sem corrida

**Files:**
- Modify: `identity/controller/UsuarioController.java` (`POST /api/usuarios/admin`, só ADMIN, 201, com `EntregaCredenciais` como em `/instituicao`)
- Modify: `identity/service/GestaoContasService.java` (`definirAtiva` bloqueia os ADMIN ativos antes de contar)
- Modify: `identity/repository/UsuarioRepository.java` (`@Lock(PESSIMISTIC_WRITE) @Query("select u from Usuario u join u.papeis p where p.nome = 'ADMIN' and u.contaAtiva = true") List<Usuario> adminsAtivosParaAtualizar()`)
- Test: `identity/service/GestaoContasServiceTest.java`, `identity/AdminsSimultaneosTest.java` (integração)

**Interfaces:**
- Consumes: `ContaService.criarConta(new NovaConta(nome, email, "ADMIN", contaService.instituicaoDoAutor(autor)))`, `EntregaCredenciais.senha(...)`.
- `definirAtiva(id, false, autor)`: mantém "Não pode desativar a sua própria conta." e "Não é possível desativar o último administrador ativo."; a contagem passa a ser `adminsAtivosParaAtualizar().size()` (dentro da transação, com o lock).

- [ ] **Step 1: testes que falham:**
  - `criarAdminDevolveContaComPapelAdmin` (controller ou serviço: papel `ADMIN`, `credenciaisEnviadas` conforme a entrega).
  - `desativarUltimoAdminDa422` (com o lock: lista com 1 elemento).
  - `AdminsSimultaneosTest.doisAdminsNaoSeDesativamAoMesmoTempo`: `@SpringBootTest` (base do `.env`, sem admin inicial, limpa o que cria); cria os ADMIN A e B (únicos ativos no teste: desativa temporariamente outros ADMIN ativos da base e repõe-nos no fim); duas threads com `CountDownLatch` chamam `definirAtiva(B, false, autorA)` e `definirAtiva(A, false, autorB)`; no fim, pelo menos um continua ativo e exatamente uma chamada falhou com `RegraNegocioException`.
  Run: `./mvnw -o -q test -Dtest='GestaoContasServiceTest,AdminsSimultaneosTest'` → FAIL (a rota/lock não existem; o teste simultâneo falha sem o lock — confirmar que falha antes de ligar o lock).
- [ ] **Step 2: implementar.**
- [ ] **Step 3:** → PASS; `./mvnw -o -q test` → verde.
- [ ] **Step 4: commit** `feat(contas): criar administradores e desativação segura com pedidos simultâneos`.

### Task 4: Link de redefinição da senha de um ADMIN

**Files:**
- Create: `src/main/resources/db/migration/V16__redefinicao_senha.sql` (tabela da spec 1.6; índice único em `token_hash`; índice em `usuario_id`)
- Create: `identity/entity/RedefinicaoSenha.java`, `identity/repository/RedefinicaoSenhaRepository.java`
- Create: `identity/service/RedefinicaoSenhaService.java`
- Create: `identity/dto/RedefinirSenhaRequest.java` (`@NotBlank token`, `@NotBlank novaSenha`)
- Modify: `identity/service/ContaService.java` (`podeReporSenha`: ADMIN pode escolher um alvo ADMIN; a decisão do caminho fica no controller)
- Modify: `identity/controller/UsuarioController.java` (`repor-senha`: alvo ADMIN → `RedefinicaoSenhaService.pedir(alvoId, autor)`; outros → senha temporária como hoje)
- Modify: `identity/controller/AuthController.java` (ou o controller de `/api/auth`): `POST /api/auth/redefinir-senha` → 204
- Modify: `config/SecurityConfig.java` (`/api/auth/redefinir-senha` em `permitAll`)
- Modify: `seguranca/limite/FiltroLimitePedidos.java` (`ROTAS` inclui `/api/auth/redefinir-senha`)
- Modify: `notificacao/service/ModeloEmail.java` (`Email linkRedefinicao(String para, String nome, String link, Instant expiraEm)`)
- Modify: `shared/exception/` + `ErroApiHandler` se preciso: exceção para **502** (`EmailIndisponivelException`)
- Test: `identity/service/RedefinicaoSenhaServiceTest.java`, `notificacao/service/ModeloEmailTest.java`, `identity/service/ContaServiceTest` (regra da coordenação)

**Interfaces:**
- `RedefinicaoSenhaService`:
  - `SenhaRepostaResponse pedir(Long alvoId, Authentication autor)` — alvo ADMIN ativo ou não; recusa o próprio (422); exige `EnvioEmail.ligado()` (422); anula os pendentes do alvo (`anulado_em = agora`); grava o hash; envia `ModeloEmail.linkRedefinicao` com `app.frontend.url + "/redefinir-senha?token=" + token`; se `enviar` devolver `false` → anula o registo e lança `EmailIndisponivelException` (502); regista `SENHA_REPOSTA` (alvo, email do autor); devolve `new SenhaRepostaResponse(alvoId, null, true)`.
  - `void usar(String token, String novaSenha)` — procura pelo hash; inexistente, `usado_em`, `anulado_em` ou `expira_em <= agora` → 400 (mensagem global); regra dos 12+ (a mesma de `AutenticacaoService`, `seguranca.getSenhaMinimaGestao()`); grava o hash da senha, `alteracaoSenhaObrigatoria = false`, `usado_em = agora`, `protecaoLogin.limparConta(id)`, regista `SENHA_ALTERADA`.
  - Usa `SecureRandom` (32 bytes, Base64 URL sem padding) e `MessageDigest` SHA-256 → hex.
- A senha antiga não muda em `pedir`.

- [ ] **Step 1: testes que falham:**
  - `pedirSemEmailDa422`, `pedirParaOProprioDa422`, `pedirGuardaSoOHash` (o valor gravado tem 64 caracteres hex e é diferente do token enviado no email), `pedirAnulaOsAnteriores`, `pedirComFalhaDoEmailDa502EAnula`, `pedirNaoMudaASenhaAntiga` (hash do alvo igual antes e depois), `pedirRegistaSenhaReposta`, `respostaNaoTrazNemSenhaNemLink`.
  - `usarComTokenValidoDefineASenha` (hash novo, `alteracaoSenhaObrigatoria` falso, `usado_em` preenchido, bloqueio limpo), `usarDuasVezesDa400`, `usarExpiradoDa400`, `usarAnuladoDa400`, `usarSenhaCurtaDa400`.
  - `ModeloEmailTest.linkRedefinicaoLevaOLinkEAValidade`.
  - `coordenacaoNaoRepoeAdmin` (continua 403).
  Run: `./mvnw -o -q test -Dtest='RedefinicaoSenhaServiceTest,ModeloEmailTest,ContaService*'` → FAIL.
- [ ] **Step 2: implementar** (migração, entidade com `smallint`/`varchar` coerentes, serviço, rotas, segurança, filtro).
- [ ] **Step 3:** → PASS; `./mvnw -o -q test` → verde (inclui `GestaoEstagiosApplicationTests` com a V16).
- [ ] **Step 4: commit** `feat(contas): link de redefinição da senha de um administrador`.

### Task 5: `GET /api/seguranca/bloqueios`

**Files:**
- Modify: `seguranca/bloqueio/RepositorioTentativas.java` (`List<BloqueioAtivo> emCurso(Instant agora)`)
- Create: `seguranca/bloqueio/BloqueioAtivo.java` (record da spec 1.2)
- Modify: `seguranca/acessos/SegurancaController.java` (`GET /bloqueios`)
- Test: `seguranca/bloqueio/RepositorioTentativasIT.java` (integração), `seguranca/acessos/SegurancaControllerTest` ou teste do serviço

**Interfaces:**
- Produces: `record BloqueioAtivo(String identificador, Long usuarioId, String nomeUsuario, int falhas, Instant bloqueadoAte, String ultimoIp, String navegador)`.
- SQL: `tentativa_login t` com `bloqueado_ate > ?`, `left join usuario u on lower(u.email) = t.identificador`, `left join estudante e on lower(e.numero_estudante) = t.identificador` (conta = u ou o usuario do estudante), último `registo_acesso` desse identificador (`distinct on` ou subconsulta lateral), ordenado por `bloqueado_ate desc`.
- Nota: `falhas` fica a 0 depois do bloqueio (`bloquear` recomeça a contagem); devolver o limite configurado (`seguranca.getMaxFalhas()`) quando o valor guardado for 0, e documentar.

- [ ] **Step 1: testes que falham:** `emCursoSoOsAtivos` (um expirado e um ativo → só o ativo), `emCursoResolveContaPeloEmailEPeloNumero`, `emCursoTrazOUltimoIp`.
  Run: `./mvnw -o -q test -Dtest=RepositorioTentativasIT` → FAIL.
- [ ] **Step 2: implementar.**
- [ ] **Step 3:** → PASS; `./mvnw -o -q test` → verde.
- [ ] **Step 4: commit** `feat(seguranca): lista dos bloqueios em curso`.

### Task 6: `GET /api/painel/admin` e emails falhados

**Files:**
- Create: `painel/service/PainelAdminService.java`, `painel/dto/PainelAdminResponse.java` (records aninhados como no JSON da spec 1.1), `painel/controller/PainelAdminController.java` (`/api/painel/admin` e `/api/painel/admin/emails-falhados`, `hasRole('ADMIN')`)
- Create: `painel/dto/EmailFalhadoResponse.java`
- Modify (consultas agregadas): `empresas/repository/EmpresaRepository.java`, `identity/repository/UsuarioRepository.java`, `seguranca/acessos/RegistoAcessoRepository.java`, `notificacao/repository/NotificacaoRepository.java` — ou um `JdbcTemplate` no próprio serviço com uma consulta por tabela (escolher o que mexe menos; registar no ledger)
- Test: `painel/service/PainelAdminServiceTest.java` (séries e regras com dados preparados em mocks), `painel/PainelAdminIT.java` (integração, base do `.env`: as consultas correm e devolvem a forma certa)

**Interfaces:**
- Consumes: `EstadoIaService.estado()`, `EnvioEmail.ligado()`, `RepositorioTentativas.emCurso(agora).size()` (Task 5).
- `PainelAdminResponse(Empresas empresas, Contas contas, Acessos acessos, Email email, EstadoIaResponse ia)` com os campos exatos da spec 1.1; `externas` = empresas com `tipo = EXTERNA`.
- Séries montadas no serviço a partir de contagens por dia/hora (`date_trunc` em `Africa/Luanda`), preenchendo zeros.
- `emailsFalhados()`: `email_estado = FALHOU` e `criada_em >= agora − 7 dias`, até 50, mais recentes primeiro → `EmailFalhadoResponse(Long id, String para, TipoNotificacao tipo, String titulo, Instant criadaEm, short tentativas)`.

- [ ] **Step 1: testes que falham:** `seriesTemSeteEVinteEQuatroPosicoes`, `diaDeLuandaContaNoDiaSeguinte` (evento 23:30Z de ontem conta em "hoje"), `mediaDeFalhasDosSeteDias`, `maisAntigaPorAprovar`, `adminsAtivosContados`, `emailDesligadoMostraLigadoFalse`, `emailsFalhadosSoDosSeteDias`; `PainelAdminIT.respondeComTodasAsSecoes`.
  Run: `./mvnw -o -q test -Dtest='PainelAdminServiceTest,PainelAdminIT'` → FAIL.
- [ ] **Step 2: implementar.**
- [ ] **Step 3:** → PASS; `./mvnw -o -q test` → verde.
- [ ] **Step 4: commit** `feat(painel): resumo do ADMIN e emails falhados`.

### Task 7: Percurso e2e do ADMIN

**Files:**
- Create: `scripts/e2e-admin.sh` (base `gestao_estagios_e2e_admin`, porta livre — ver as usadas — `--spring.mail.host=`; esqueleto do `e2e-fase6.sh`)

- [ ] **Step 1:** passos com `passo`:
  1. `GET /painel/admin` (ADMIN) → 200 com `contas.adminsAtivos == 1`; como coordenação → 403.
  2. Empresa regista-se → painel `empresas.porAprovar == 1` e `maisAntiga.nome`; aprovar → `contaPorAtivar == True` e `conviteExpiraEm` preenchido na empresa; ativar a conta pelo convite → `contaPorAtivar == False`.
  3. `POST /usuarios/admin` → 201 papel ADMIN, `credenciaisEnviadas == False`; login do novo ADMIN e troca de senha (12+).
  4. ADMIN 1 desativa a própria conta → 422; desativa o ADMIN 2 → 200; tenta desativar-se outra vez → 422; reativa o ADMIN 2.
  5. `POST /usuarios/{admin2}/repor-senha` (email desligado) → 422 com a mensagem; coordenação a repor ADMIN → 403.
  6. 5 senhas erradas para a coordenação → `GET /seguranca/bloqueios` tem `coord@insutec.ao`; `GET /usuarios?papel=INSTITUICAO` traz `bloqueadaAte`; painel `contas.bloqueadasAgora == 1` e `acessos.falhas24h >= 5`.
  7. `POST /auth/redefinir-senha` com token inventado → 400 com a mensagem.
  8. `GET /painel/admin/emails-falhados` → 200 lista vazia.
  Run: `bash scripts/e2e-admin.sh` → 0 falhas.
- [ ] **Step 2: regressão:** os 11 e2e existentes e `./mvnw -o -q test` → 0 falhas.
- [ ] **Step 3: commit** `test(admin): percurso e2e da área do ADMIN`.

### Task 8: Documentação

**Files:**
- Create: `docs/api/painel-admin.md`
- Modify: `docs/api/contas.md` (criar ADMIN, campos novos, repor senha de ADMIN por link, proteções), `docs/api/empresas.md` (campos novos), `docs/api/seguranca.md` (bloqueios), `docs/api/autenticacao.md` (redefinir senha), `docs/api/README.md` (índice), `rotas.md`
- Modify: `docs/02-tecnologias-e-decisoes.md` (decisões da spec com as alternativas: link em vez de senha para ADMIN, lock na desativação, séries aproximadas), `docs/03-arquitetura.md` (V16, rotas), `docs/04-fluxos.md` (fluxo do link), `docs/06-testes.md` (e2e-admin), `docs/07-estado-e-proximas-fases.md`, `docs/README.md` (histórico)

- [ ] **Step 1:** ler cada ficheiro antes de o editar; editar com `Edit`.
- [ ] **Step 2:** `grep -n "Contas ADMIN não\|ADMIN repõe qualquer conta que não seja ADMIN" docs/ -r` → nada desatualizado.
- [ ] **Step 3: commit** `docs: área do ADMIN (backend)`.
