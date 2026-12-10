# Compatibilidade segundo a monografia — plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A compatibilidade passa a seguir a monografia: elegibilidade, P = Σ wᵢ × Cᵢ e Score = α·P + (1−α)·S. Cada resultado vem explicado e, para o estudante, com sugestões.

**Architecture:**
- O cálculo continua puro em `CalculadoraCompatibilidade`, que recebe um `DadosCompatibilidade` alargado; a elegibilidade fica numa classe pura própria.
- `ServicoCompatibilidade` junta os dados novos (ano, áreas de interesse, vetor INTERESSES, texto do perfil).
- Recomendações, candidaturas e o formulário da vaga passam a usar o resultado `elegivel`.
- No frontend, um componente partilhado mostra a explicação nos três painéis.

**Tech Stack:** Spring Boot 4 / Java 21 / Postgres + pgvector / Flyway; Angular 22 (signals, OnPush) / Vitest.

**Spec:** `docs/superpowers/specs/2026-12-10-compatibilidade-monografia-design.md` (neste ramo).

## Global Constraints

- **Pesos e α:**
  - CC01 Área de formação 25 · CC02 Competências técnicas 30 · CC03 Nível académico 20 · CC04 Interesses profissionais 15 · CC05 Localização e modalidade 10;
  - α = 0,6;
  - ficam em `app.ia.criterios.*` e `app.ia.alfa`.
- **Escala de S:** `semelhancaMinima` 0,30 → 0 e `semelhancaMaxima` 0,85 → 100 (inalterada).
- **Arredondamentos:** P, S e Score mostram-se com 1 casa (formato pt: «88,7»); o total no anel é um inteiro arredondado; a candidatura grava `valorExato` com 2 casas, como hoje.
- **Redistribuição:** um critério não avaliado sai de P e os outros pesos reescalam-se para somar 100. Sem S → Score = P; sem nenhum Cᵢ → Score = S; sem os dois → null.
- **Competência obrigatória em falta** nunca exclui; conta 0 no CC02.
- **Excluído:** vê a vaga, não entra nas recomendações e `POST` de candidatura dá 422 com os motivos.
- **Texto:** português de Portugal. Estudante na 2.ª pessoa formal («o seu perfil», «indique») e os outros na 3.ª, como já faz `Leitor`. Todas as sugestões terminam com «Só se for verdade.»
- **Ficheiros por gravar do utilizador no `main`:** `CalculadoraCompatibilidade.java`, `CompetenciaPedida.java`, `VagaService.java` e `application.yaml`. Mexe-se neles neste ramo, mas não se junta ao `main` sem o utilizador os gravar ou descartar.
- **Backend:**
  - worktree `gestao-estagios/.worktrees/compatibilidade-monografia` (`ln -s ../../.env .env`; tirar antes de juntar);
  - testes `./mvnw test`, nunca em simultâneo com os do frontend.
- **Frontend:**
  - worktree `gestao-estagios-fd/.worktrees/compatibilidade-monografia` (`ln -s ../../node_modules node_modules`);
  - testes `npx ng test --watch=false`, build `npx ng build`.
- **Commits:** caminhos exatos (nunca `-a`), terminados com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. Um estudante sem curso, sem ano e sem áreas, numa vaga sem requisitos, continua com Score (só CC02, CC05 e S) e o ecrã explica a redistribuição. Teste na Task 3.
2. Uma vaga muda os requisitos depois de haver candidatos: as candidaturas ativas ficam com `elegivel=false` e aparecem no fim da lista da empresa, sem percentagem. Teste na Task 5.
3. O estudante muda o ano ou o curso e passa a ser elegível: o botão Candidatar volta a ligar-se e a vaga volta às recomendações. Teste na Task 5.
4. Área da vaga escrita com outra caixa ou acentos («informatica e sistemas de informação») conta como igual a uma área escolhida. Teste na Task 3.
5. Candidaturas antigas, anteriores à V33 (`elegivel` null), são recalculadas uma vez ao arrancar e não ficam sem valor. Teste na Task 5.

---

### Task 1: Dados novos (V33), áreas de interesse e vetor INTERESSES

**Files:**
- Create:
  - `src/main/resources/db/migration/V33__compatibilidade_monografia.sql`
  - `src/main/java/com/insutec/gestao_estagios/estudantes/entity/AreaInteresse.java`
  - `src/main/java/com/insutec/gestao_estagios/estudantes/repository/AreaInteresseRepository.java`
- Modify:
  - `vagas/entity/Vaga.java`
  - `estudantes/entity/Estudante.java`
  - `candidaturas/entity/Candidatura.java`
  - `ia/vetores/TipoVetor.java`, `ComposicaoTextos.java`, `MarcadorVetores.java`, `ProcessadorVetores.java`
- Test:
  - `estagios/PlanoAtividadesEsquemaIntegracaoTest.java`, or a new `ia/CompatibilidadeEsquemaIntegracaoTest.java` following its `coluna(...)` style
  - `ia/vetores/ComposicaoTextosTest.java`, `ia/vetores/MarcadorVetoresTest.java`

**Interfaces — Produces:**
- `Vaga`: `boolean soCursosIndicados`, `Short anoMinimo`, `boolean modalidadeExigida` (getters/setters).
- `Estudante.getAreasInteresse(): Set<AreaInteresse>`, com `@ManyToMany` em `estudante_area_interesse`.
- `AreaInteresse(Long id, String nome)` e `AreaInteresseRepository.findAllByOrderByNomeAsc()`.
- `Candidatura`: `Boolean elegivel` (null = ainda não recalculado no modelo novo) e `@Query` de gravação `gravarResultado(long id, BigDecimal valor, Boolean elegivel)` em `CandidaturaRepository`, que substitui `gravarCompatibilidade`.
- `TipoVetor.INTERESSES`, `ComposicaoTextos.interesses(Estudante): String` (nomes das áreas, um por linha, ordenados), `MarcadorVetores.interesses(long estudanteId)`.

**Migration V33 content:**
- `vaga`:
  - `so_cursos_indicados boolean not null default false`;
  - `ano_minimo smallint null check (ano_minimo between 1 and 5)`;
  - `modalidade_exigida boolean not null default false`.
- `area_interesse (id bigserial pk, nome varchar(120) unique not null)`, já preenchida com as 10 áreas do spec §7, por esta ordem:
  - Informática e Sistemas de Informação;
  - Redes e Telecomunicações;
  - Engenharia Civil;
  - Gestão e Administração;
  - Contabilidade e Finanças;
  - Direito;
  - Economia;
  - Recursos Humanos;
  - Marketing e Comunicação;
  - Arquitetura.
- `estudante_area_interesse (estudante_id fk on delete cascade, area_interesse_id fk, pk(ambos))`.
- `candidatura.elegivel boolean null`.
- `vetor_ia`: refazer `ck_vetor_ia_tipo` com `'INTERESSES'`.

- [ ] **Step 1:** Test `v33CriaCamposDaCompatibilidade`:
  - os 3 campos de `vaga` e `candidatura.elegivel` existem;
  - `select count(*) from area_interesse` = 10;
  - inserir um `vetor_ia` com tipo `INTERESSES` não falha.

  Test `ComposicaoTextosTest.interessesSaoOsNomesOrdenados`: um estudante com «Direito» e «Economia» dá `"Direito\nEconomia"`; sem áreas dá `""`.
- [ ] **Step 2:** Run `./mvnw -q test -Dtest='*EsquemaIntegracaoTest,ComposicaoTextosTest'`. Expected: FAIL, porque não há colunas nem método.
- [ ] **Step 3:** Escrever a migração, as entidades e o enum. Em `ProcessadorVetores`, `case INTERESSES` usa `estudantes.findById(id).map(composicao::interesses)`, e o nome legível é «Vetor dos interesses do estudante X».
- [ ] **Step 4:** Run o mesmo comando. Expected: PASS. Depois `./mvnw -q test-compile`: compila.
- [ ] **Step 5:** Commit: `feat(ia): campos da compatibilidade segundo a monografia (V33)`.

### Task 2: Elegibilidade (classe pura)

**Files:**
- Create: `ia/compatibilidade/Elegibilidade.java`
- Test: `ia/compatibilidade/ElegibilidadeTest.java`

**Interfaces — Produces:** `record Resultado(boolean elegivel, List<String> motivos)` e `static Resultado avaliar(DadosCompatibilidade d, Leitor leitor)`. A Task 3 acrescenta ao `DadosCompatibilidade` os campos lidos aqui:

- `boolean soCursosIndicados`, `Short anoMinimo`, `boolean modalidadeExigida`;
- `Short anoEstudante`;
- `Set<String> areasInteresse`;
- `Double semelhancaInteresses`;
- `String textoPerfil` (resumo + texto do CV, para as pistas).

Esses campos acrescentam-se nesta task, com os construtores de teste atualizados.

- [ ] **Step 1:** Testes:
  - `semRequisitosEhElegivel`;
  - `soCursosIndicadosForaDaLista` → motivo «A vaga só aceita os cursos indicados pela empresa.» (estudante) e «A vaga só aceita os cursos indicados; o curso do estudante não está entre eles.» (empresa);
  - `semCursoComCursosExigidos` → «Indique o seu curso no perfil.»;
  - `anoAbaixoDoMinimo` (mínimo 5, ano 4) → «A vaga exige o 5.º ano; indicou o 4.º.»;
  - `anoPorIndicarComMinimo` → «Indique o seu ano no perfil.»;
  - `modalidadeExigidaRemotoSemDeslocar` (vaga PRESENCIAL, estudante REMOTO, não aceita deslocar) → «A vaga exige trabalho presencial e prefere remoto sem se deslocar.»;
  - `modalidadeExigidaMasAceitaDeslocar` → elegível;
  - `competenciaObrigatoriaEmFaltaNaoExclui` → elegível;
  - `variosMotivosPelaOrdem` → curso, ano, modalidade.
- [ ] **Step 2:** Run `./mvnw -q test -Dtest=ElegibilidadeTest`. Expected: FAIL (não compila).
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** Run o mesmo comando. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(ia): elegibilidade da monografia (fase 1)`.

### Task 3: Calculadora — P, S, Score, explicações, pistas e sugestões

**Files:**
- Modify:
  - `ia/compatibilidade/CalculadoraCompatibilidade.java` (reescrita);
  - `ia/IaProperties.java` (`Pesos` → `Criterios {area=25, competencias=30, nivel=20, interesses=15, localizacao=10}`, `double alfa = 0.6`);
  - `src/main/resources/application.yaml` (bloco `app.ia.pesos` → `criterios` e `alfa`);
  - `ia/compatibilidade/dto/*`.
- Create:
  - `dto/CriterioResponse.java`, `dto/SemanticaResponse.java`, `dto/Formula.java`, `dto/Sugestao.java`, `dto/CodigoCriterio.java` (enum CC01…CC05);
  - remover `ComponenteResponse.java` e `ChaveComponente.java`.
- Test: `ia/compatibilidade/CalculadoraCompatibilidadeTest.java` (reescrita), `ia/IaPropertiesTest.java`.

**Interfaces — Produces:**
- `CompatibilidadeResponse(EstadoCompatibilidade estado, Integer compatibilidade, boolean elegivel, List<String> motivos, Formula formula, List<CriterioResponse> criterios, SemanticaResponse semantica, List<Sugestao> sugestoes, Instant calculadoEm, @JsonIgnore Double valorExato)`, com `aCalcular()`.
- `Formula(double alfa, Double p, Double s, Double score)`.
- `CriterioResponse(CodigoCriterio codigo, String nome, int peso, Double pesoEfetivo, boolean avaliado, Integer valor, Double pontos, String explicacao, DetalheCompetencias detalhe)`.
- `SemanticaResponse(boolean avaliada, Double cosseno, Integer valor, String explicacao, List<String> pistasTem, List<String> pistasFalta)`.
- `Sugestao(String texto, Integer ganho)`.
- `CalculadoraCompatibilidade.calcular(DadosCompatibilidade, Leitor): CompatibilidadeResponse`.
- `static Formula combinar(Map<CodigoCriterio,Integer> valoresAvaliados, Integer s, Map<CodigoCriterio,Integer> pesos, double alfa)`, testável à parte.

Para um excluído, a resposta traz `elegivel=false`, `motivos`, e `compatibilidade`, `formula` e `valorExato` a null. Os critérios e a semântica calculam-se na mesma, para o estudante ver o resto, e não há sugestões.

- [ ] **Step 1:** Testes (`Leitor.ESTUDANTE`, salvo indicação):
  - `tabela9O1`: `combinar({CC01:100,CC02:80,CC03:100,CC04:90,CC05:80}, 86, pesos, 0.6)` → p = 90.5, score = 88.7 (±0.05);
  - `tabela9O2`: `{100,60,100,70,100}`, s = 72 → p = 83.5, score = 78.9;
  - `semSUsaP` → score = p; `semCriteriosUsaS` → score = s;
  - `redistribuiQuandoInteressesNaoAvaliado`: CC04 não avaliado → pesos efetivos 25/0.85, 30/0.85…; a explicação do CC04 diz «O peso (15) foi repartido pelos outros critérios porque ainda não escolheu áreas.»;
  - `cc03SemMinimoContaCem` e `cc03AnoAcimaDoMinimoContaCem`; `cc03SemAnoNemMinimoNaoAvaliado`;
  - `cc04AreaIgualSemAcentosContaCem` (área da vaga «informatica e sistemas de informação», escolhida «Informática e Sistemas de Informação») → 100;
  - `cc04UsaSemelhancaQuandoDiferente` (cosseno 0,64) → 62;
  - `cc02CompetenciaObrigatoriaEmFalta`: explicação contém «Falta: SQL (obrigatória)»;
  - `pistasSemAcentosEMaiusculas`: competências da vaga [Java, Docker], texto do perfil «Programo em JAVA» → pistasTem = [Java], pistasFalta = [Docker];
  - `sugestaoCompetenciaComGanhoExato`: o ganho é igual a round(score com a competência no nível pedido − score atual);
  - `sugestoesOrdenadasNoMaximoTres`;
  - `sugestaoTerminaComSoSeForVerdade`;
  - `empresaNaoRecebeSugestoes` (`Leitor.EMPRESA` → lista vazia);
  - `excluidoSemScoreComMotivos`;
  - `estudanteSemDadosNumaVagaSemRequisitos` (Review Focus 1): sem curso → CC01 = 0 (como hoje), CC03 e CC04 não avaliados, score calculado com CC01, CC02, CC05 e S.
- [ ] **Step 2:** Run `./mvnw -q test -Dtest='CalculadoraCompatibilidadeTest,IaPropertiesTest'`. Expected: FAIL.
- [ ] **Step 3:** Implementar.
  - CC01, CC02 e CC05 reaproveitam as regras atuais (mesmas frases, adaptadas à 2.ª pessoa formal).
  - Para normalizar, usar `java.text.Normalizer` (NFD, tirar marcas) e `toLowerCase(Locale.ROOT)`.
  - A sugestão com ganho recalcula com uma cópia de `DadosCompatibilidade`, alterando `niveisEstudante` ou `areasInteresse`.
- [ ] **Step 4:** Run o mesmo comando. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(ia): pontuação da monografia com explicação e sugestões`.

### Task 4: Serviço, recomendações e candidaturas

**Files:**
- Modify:
  - `ia/compatibilidade/ServicoCompatibilidade.java` (o método `dados(...)` passa a ler ano, áreas, `semelhanca(INTERESSES, estudanteId, VAGA_AREA, vagaId)` e textoPerfil = resumo + cvTexto);
  - `ia/recomendacoes/RecomendacaoService.java` (filtrar `elegivel`);
  - `candidaturas/service/CandidaturaService.java` (`candidatar`: não elegível → `RegraNegocioException` com «Não cumpre os requisitos obrigatórios: » + motivos juntos por « »; grava `elegivel`);
  - `CandidaturaRepository` (ordenação da empresa: `order by c.elegivel desc nulls last, c.compatibilidade desc nulls last, …`; o mesmo em `daEmpresa` quando ordena por compatibilidade);
  - `CandidaturaResponse` (acrescentar `Boolean elegivel`).
- Test: `ia/compatibilidade/ServicoCompatibilidadeTest.java`, `ia/recomendacoes/RecomendacaoServiceTest.java` e um teste de integração `ia/CompatibilidadeMonografiaIntegracaoTest.java`.

**Interfaces — Consumes:** Tasks 1–3. **Produces:** `ServicoCompatibilidade.atualizarCandidaturasDaVaga/DoEstudante` passa a gravar `(valor, elegivel)` via `gravarResultado`.

- [ ] **Step 1:** Testes:
  - `recomendacoesExcluemNaoElegiveis`;
  - `candidatarNaoElegivelDa422` (mensagem começa por «Não cumpre os requisitos obrigatórios:» e contém «5.º ano»);
  - `candidatarElegivelGravaElegivelTrue`;
  - `estudanteMudaAnoPassaAElegivel` (Review Focus 3: depois de atualizar o ano, a vaga volta às recomendações e candidatar funciona);
  - `areaInteresseUsaVetorInteresses` (o mock de `RepositorioVetores` devolve um cosseno para `(INTERESSES, VAGA_AREA)`).
- [ ] **Step 2:** Run `./mvnw -q test -Dtest='ServicoCompatibilidadeTest,RecomendacaoServiceTest,CompatibilidadeMonografiaIntegracaoTest'`. Expected: FAIL.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** Run o mesmo comando. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(ia): elegibilidade nas recomendações e candidaturas`.

### Task 5: API dos requisitos da vaga, perfil com áreas e recálculo único

**Files:**
- Modify:
  - `vagas/dto/RegistrarVagaRequest.java`, `EditarVagaRequest.java`, `VagaResponse.java` (`soCursosIndicados`, `anoMinimo` com `@Min(1) @Max(5)` e mensagem «O ano mínimo deve estar entre 1 e 5.», `modalidadeExigida`);
  - `vagas/service/VagaService.java`;
  - `vagas/service/EdicaoVagaService.java` (`CRITICOS` += `soCursosIndicados`, `anoMinimo`, `modalidadeExigida`; mudança → `atualizarCandidaturasDaVaga`);
  - `estudantes/dto/AtualizarPerfilRequest.java` (`List<Long> areasInteresse`, `@Size(max=3, message="Escolha no máximo 3 áreas.")`) e `PerfilEstudanteResponse.java` (`List<AreaResumo> areasInteresse`);
  - `estudantes/service/EstudanteService.java` (gravar áreas; `marcador.interesses(id)` e `atualizarCandidaturasDoEstudante` quando mudam).
- Create:
  - `estudantes/controller/AreaInteresseController.java` (`GET /api/areas-interesse` → `[{id, nome}]`, qualquer sessão);
  - `ia/compatibilidade/RecalculoInicial.java` (`ApplicationRunner`: candidaturas ativas com `elegivel` null → recalcula e grava; regista no log quantas).
- Test: `vagas/VagaRequisitosObrigatoriosIntegracaoTest.java`, `estudantes/AreasInteresseIntegracaoTest.java`, `ia/compatibilidade/RecalculoInicialTest.java`.

- [ ] **Step 1:** Testes:
  - `vagaGravaRequisitosObrigatorios` (POST e PUT, depois GET);
  - `anoMinimoForaDoIntervalo` → 400 com a mensagem;
  - `mudarRequisitosComCandidatosPedeConfirmacao` (alteração crítica);
  - `requisitosMudamCandidaturaFicaNaoElegivelNoFim` (Review Focus 2);
  - `perfilGravaAteTresAreas` e `quatroAreasDa400`;
  - `areaInexistenteDa404` («Área de interesse não encontrada.»);
  - `getAreasInteresseOrdenadas`;
  - `recalculoInicialPreencheElegivelNull` (Review Focus 5).
- [ ] **Step 2:** Run os testes novos. Expected: FAIL.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** Run `./mvnw test > /tmp/claude-1000/s/322159023432/scratchpad/suite.log 2>&1`. Expected: BUILD SUCCESS, 0 falhas. Corrigir os testes antigos que esperavam `componentes` ou os pesos 50/30/10/10, para o modelo novo.
- [ ] **Step 5:** Atualizar a documentação:
  - `docs/api/ia.md`: o formato novo, as regras da Tabela 8 e o exemplo com a Tabela 9;
  - `docs/api/vagas.md`;
  - a doc da API do perfil do estudante;
  - `02` (decisão), `03` (V33), `04` (fluxo), `07` (estado, próxima V34) e a linha no `docs/README.md`.

  Commit: `feat(ia): requisitos obrigatórios da vaga, áreas de interesse e recálculo`.

### Task 6: Frontend — explicação da compatibilidade (componente partilhado)

**Files (frontend):**
- Modify:
  - `src/app/shared/dominio/vagas.ts` (tipos `Compatibilidade`, `Criterio`, `Semantica`, `Formula`, `Sugestao`; remover `Componente`);
  - `src/app/features/estudante/regras/candidaturas.ts:95` e `empresa/recrutamento/candidato/painel-candidato.component.ts:47` (ler `criterios.find(c => c.codigo === 'CC02')?.detalhe`);
  - fixtures em `estudante/regras/fixtures.ts` e `empresa/recrutamento/fixtures.ts`.
- Create: `src/app/shared/ui/compatibilidade-explicada/compatibilidade-explicada.component.{ts,html,css,spec.ts}`.
- Use em:
  - `estudante/vagas/painel-vaga.component.html` (substitui a lista `.componentes`);
  - `estudante/candidaturas/painel-candidatura.component.html`;
  - `empresa/recrutamento/candidato/painel-candidato.component.html`.

**Interfaces — Produces:** `<app-compatibilidade-explicada [compat]="Compatibilidade" [paraEstudante]="boolean" />`.

Secções, como na pré-visualização https://claude.ai/artifact/R1kFmkWHbCra9EUvrowtDD:
- «Como chegámos a X %»: tabela CC01–CC05 (peso, Cᵢ, pontos), linha **P = …**, linha **S = …** e **Score = 0,6 × P + 0,4 × S = …**;
- «Porquê cada parte»: CC02 com a tabela de competências; S com as pistas e o botão «Como se calcula a semelhança?», fechado por omissão, com os 4 passos e a conta com o cosseno;
- «Como subir a compatibilidade», só se `paraEstudante`.

No caso de excluído, mostra só «Não cumpre os requisitos obrigatórios» e a lista de motivos.

- [ ] **Step 1:** Spec do componente:
  - `mostraAContaDaTabela9` (fixture O1 → textos «90,5», «86», «88,7»);
  - `semanticaFechadaPorOmissaoEAbreComOBotao`;
  - `cosseno` (a conta «(0,64 − 0,30) ÷ (0,85 − 0,30) = 62 %»);
  - `sugestoesSoParaOEstudante`;
  - `excluidoMostraMotivosSemTabela`;
  - `naoAvaliadoDizQueOPesoFoiRepartido`.
- [ ] **Step 2:** Run `npx ng test --watch=false --include='src/app/shared/ui/compatibilidade-explicada/*.spec.ts'`. Expected: FAIL.
- [ ] **Step 3:** Implementar. Formatar números com `Intl.NumberFormat('pt-PT', {minimumFractionDigits:1, maximumFractionDigits:1})`.
- [ ] **Step 4:** Run o mesmo comando e depois os specs dos três painéis. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(compatibilidade): explicação segundo a monografia nos painéis`.

### Task 7: Frontend — requisitos na vaga, áreas no perfil, excluídos

**Files (frontend):**
- Modify:
  - `empresa/recrutamento/vaga-form/regras.ts` e o template do formulário da vaga: secção «Requisitos obrigatórios» com «Só aceitar os cursos indicados» (só ativo com cursos-alvo), «Ano mínimo» (select: sem mínimo, 1.º…5.º) e «Exigir a modalidade»;
  - `ORDEM_CRITICOS` += os três;
  - `estudante/perfil/painel-sobre.component.*`: fichas «Áreas que lhe interessam (até 3)», lidas de `GET /api/areas-interesse`;
  - `estudante/vagas/vagas.component.html`: selo «Não cumpre» quando `compatibilidade.elegivel === false`;
  - `estudante/vagas/painel-vaga.component.*`: «Candidatar-me» desligado com os motivos;
  - `empresa/recrutamento/vaga/vaga.component.html`: candidatura com `elegivel === false` → «Não cumpre», sem percentagem;
  - `estudante/guias.ts`, se o guia do perfil falar da compatibilidade.
- Test: os specs existentes de cada um (vaga-form regras, painel-sobre, painel-vaga, vagas, vaga da empresa).

- [ ] **Step 1:** Testes:
  - `regras`: `paraPedido` envia `soCursosIndicados`, `anoMinimo` e `modalidadeExigida`;
  - `painel-sobre`: escolher uma quarta área fica desligado; o PUT envia `areasInteresse: [ids]`;
  - `painel-vaga`: com `elegivel:false` o botão está `disabled` e mostra «A vaga exige o 5.º ano»;
  - `vaga.component` (empresa): a candidatura não elegível mostra «Não cumpre» e não mostra «%».
- [ ] **Step 2:** Run os specs. Expected: FAIL.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** Run `npx ng test --watch=false`, depois `npx ng build`. Expected: tudo verde e o build sem erros.
- [ ] **Step 5:** Verificação visual no Firefox headless, como nas entregas anteriores, sem gravar dados na base de desenvolvimento: painel da vaga (elegível e excluído), painel do candidato, formulário da vaga e perfil, a 1440 px e 390 px.

  Atualizar `docs/02-decisoes.md` e `docs/README.md` do frontend.

  Commit: `feat(compatibilidade): requisitos obrigatórios, áreas de interesse e excluídos`.
