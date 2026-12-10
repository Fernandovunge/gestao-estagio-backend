# Compatibilidade segundo a monografia, explicada — desenho

Data: 2026-12-10 · Backend + frontend · Pré-visualização: https://claude.ai/artifact/R1kFmkWHbCra9EUvrowtDD

## 1. Porquê

Hoje o estudante e a empresa veem uma percentagem de compatibilidade, mas não percebem como ela foi obtida.
A monografia (secções 2.5.1 e 2.5.2, Tabelas 8 e 9) descreve um mecanismo que o sistema não segue:

- falta a fase de elegibilidade;
- os critérios são outros;
- a semelhança semântica pesa 50 % em vez de 40 %.

O utilizador decidiu (2026-12-10) que **o sistema passa a seguir a monografia**. O ecrã passa a mostrar a conta com
as mesmas fórmulas e a mesma notação, uma explicação de cada critério e, ao estudante, sugestões para subir.

O objetivo é que, na defesa, alguém com a monografia aberta possa refazer no ecrã a Tabela 9 de qualquer vaga.

## 2. Objetivos, não-objetivos, anti-objetivos

**Objetivos**

- Três fases, como na monografia:
  1. elegibilidade;
  2. pontuação ponderada P = Σ wᵢ × Cᵢ, com os 5 critérios da Tabela 8;
  3. semelhança semântica S.
- Pontuação final: Score = α × P + (1 − α) × S, com α = 0,6.
- Cada resposta traz a conta completa, o porquê de cada Cᵢ e de S, e os motivos de exclusão.
- O estudante recebe até 3 sugestões, ordenadas pelo que mais sobe.

**Não-objetivos (por agora)**

- Interesses em texto livre: fica para uma fase seguinte, se fizer falta.
- Ecrã para a coordenação editar a lista de áreas.
- Mudar a área da vaga para uma lista fechada.
- Prever o efeito exato de uma sugestão sobre S.

**Anti-objetivos** (seria um falhanço, mesmo a funcionar)

- Números no ecrã que não batem certo com a conta mostrada.
- Jargão sem explicação: «vetor» e «cosseno» aparecem sempre com uma frase simples ao lado.
- Sugestões que incentivem mentir no perfil. Levam sempre «só se for verdade».
- Excluir um estudante sem lhe dizer porquê e o que fazer.

## 3. Decisões do utilizador

| Tema | Decisão |
|---|---|
| Que modelo manda | A monografia |
| Excluído | **Vê a vaga, mas não se pode candidatar.** A vaga não entra nas recomendações. Ao abri-la vê «Não cumpre: …» e o botão Candidatar fica desligado |
| Competência obrigatória em falta | **Não exclui** (desvio assumido face à lista da 2.5.2). Conta 0 no CC02 e a explicação diz «Falta: SQL (obrigatória)» |
| Interesses profissionais (CC04) | O estudante escolhe áreas de uma lista (opção A) |
| Sugestões | Só para o estudante |
| Ecrã | Como na pré-visualização: anel; «Como chegámos a X %»; «Porquê cada parte»; «Como se calcula a semelhança?»; «Como subir» (só estudante) |

## 4. Abordagens consideradas (CC04)

- **A. Lista de áreas (escolhida).** Rápida de preencher e fácil de explicar.
- **B. Texto livre passado a vetor.** Quase repete S e é difícil de explicar.
- **C. As duas.** Mais um campo no perfil, contra o princípio de facilitar o utilizador.

Para o resto há uma só maneira sensata: estender `CalculadoraCompatibilidade` e `ServicoCompatibilidade`, que já
juntam os dados e os vetores.

## 5. O mecanismo

### 5.1 Fase 1 — elegibilidade

Na vaga há uma secção nova **«Requisitos obrigatórios»**. Os três campos são opcionais e começam desligados, para as
vagas que já existem continuarem como estão.

| Requisito | Campo na vaga | Exclui quando |
|---|---|---|
| Área de formação | `soCursosIndicados` (boolean), que usa os `cursosAlvo` | O estudante não tem curso, ou o curso não está nos cursos-alvo |
| Nível académico | `anoMinimo` (1–5, null = sem mínimo) | O estudante não indicou o ano, ou o ano é menor que o mínimo |
| Condições de realização | `modalidadeExigida` (boolean) | Vaga presencial ou híbrida e o estudante prefere remoto e não aceita deslocar-se *(chamada minha)* |

- **Documentação:** mantém-se o que a candidatura já exige hoje; nada novo nesta fase *(chamada minha)*.
- **Motivos:** cada requisito falhado dá uma frase, na 2.ª pessoa para o estudante e na 3.ª para os outros.
  Exemplos: «A vaga exige o 5.º ano; indicou o 4.º.» e «Indique o seu ano no perfil.».
- **Recomendações:** só vagas elegíveis.
- **Candidatura:** `POST` a uma vaga não elegível dá 422, com os motivos.
- **Candidaturas ativas de quem deixou de cumprir** (a empresa mudou os requisitos): mantêm-se. A empresa vê-as no fim
  da ordenação, sem percentagem, com «Não cumpre: …».
- **Mudar os requisitos** de uma vaga publicada com candidatos conta como alteração crítica, como já acontece com os
  cursos-alvo e as competências.

### 5.2 Fase 2 — P = Σ wᵢ × Cᵢ

Pesos na configuração (`app.ia.criterios`): CC01 25 · CC02 30 · CC03 20 · CC04 15 · CC05 10.

| Critério | Cᵢ (0–100) | Não avaliado quando |
|---|---|---|
| CC01 Área de formação | Curso nos cursos-alvo → 100. Senão, `reescalar(cosseno curso ↔ área da vaga)`, como hoje | O estudante não tem curso → 0, como hoje |
| CC02 Competências técnicas | Regra de hoje: obrigatória 2 pontos, desejável 1; abaixo do nível, metade; em falta, 0 | A vaga não tem competências |
| CC03 Nível académico | Ano ≥ mínimo → 100. Vaga sem mínimo → 100 («a vaga não pede um ano») | O estudante não indicou o ano e a vaga não tem mínimo |
| CC04 Interesses profissionais | Área da vaga igual a uma área escolhida (sem maiúsculas nem acentos) → 100. Senão, `reescalar(cosseno áreas escolhidas ↔ área da vaga)` | O estudante não escolheu áreas |
| CC05 Localização e modalidade | Regra de hoje (média de modalidade e local, «aceita deslocar-se» passa os zeros a 50) | Sem preferências, como hoje |

**Sem redistribuição (revisto a 2026-12-10):** a redistribuição inicial fazia um perfil vazio parecer muito compatível
(82 % só com o curso). O utilizador decidiu: pesos fixos, o que falta conta 0 (também o que falta à vaga, igual para
todos) e o ecrã diz «Conta 0 porque …».

### 5.3 Fase 3 — S e Score

- **S** = `reescalar(cosseno perfil ↔ vaga)`, como hoje: 0,30 → 0, 0,85 → 100.
- **Score** = α × P + (1 − α) × S, com α = 0,6 (`app.ia.alfa`).
- S só conta com texto do próprio estudante (resumo, CV ou competências); sem isso, S = 0 (revisto a 2026-12-10).
- O que falta conta 0: o Score sobe à medida que o perfil se completa.
- O valor grava-se na candidatura como hoje (`compatibilidade`, com 2 casas); no ecrã aparece arredondado.

### 5.4 Pistas para S

As competências da vaga são procuradas, sem maiúsculas nem acentos, no texto do perfil (resumo e texto do CV) e
divididas em «a vaga fala de, e o seu perfil também» e «… o seu perfil não».

- O ecrã chama-lhes pistas: não são a conta do cosseno.
- Sem competências na vaga, a secção não aparece.

### 5.5 Sugestões (só para o estudante, até 3, as que mais sobem primeiro)

- **Competência em falta ou abaixo do nível:** o ganho é exato. Recalcula-se o Score com essa competência no nível
  pedido e mostra-se a diferença arredondada (por exemplo «+4 %»).
- **Áreas de interesse por escolher:** ganho exato, simulando a área da vaga escolhida.
- **Ano por indicar, sem curso:** sem ganho; é preciso para ser avaliado.
- **Pistas em falta:** «conte-o no resumo ou no CV», com o ganho «sobe» (null), porque S não se prevê.

Nunca se sugere algo que só se resolve mudando de curso ou de ano. Todas as sugestões levam «Só se for verdade».

## 6. API (`CompatibilidadeResponse`)

Mantém `estado`, `compatibilidade` e `calculadoEm`. Acrescenta:

- `elegivel` (boolean) e `motivos[]`;
- `formula`: `{ alfa, p, s, score }`, com 1 casa;
- `criterios[]`: um por critério, cada um com
  - `codigo` (CC01…CC05), `nome`, `peso`, `pesoEfetivo` (depois de redistribuir), `avaliado`;
  - `valor` (Cᵢ), `pontos` (pesoEfetivo × Cᵢ / 100), `explicacao`, `detalhe` (competências, como hoje);
- `semantica`: `{ avaliada, cosseno, valor, explicacao, pistas: { tem[], falta[] } }`;
- `sugestoes[]` (só para o estudante): `{ texto, ganho }`, em que `ganho` é inteiro ou null.

`componentes[]` deixa de existir. O frontend é o único cliente e muda no mesmo ramo.

**Leitores:** a explicação vai na 2.ª pessoa para o estudante e na 3.ª para a empresa e a instituição. As sugestões só
seguem para o leitor ESTUDANTE.

## 7. Dados

Migração **V33**:

- `vaga`: `so_cursos_indicados boolean not null default false`, `ano_minimo smallint null` (1–5) e
  `modalidade_exigida boolean not null default false`;
- `area_interesse` (id, nome único), com uma lista inicial alinhada com os cursos do INSUTEC *(chamada minha:
  Informática e Sistemas de Informação, Redes e Telecomunicações, Engenharia Civil, Gestão e Administração,
  Contabilidade e Finanças, Direito, Economia, Recursos Humanos, Marketing e Comunicação, Arquitetura)*;
- `estudante_area_interesse` (estudante, área; no máximo 3).

Rotas e vetores:

- `GET /api/areas-interesse` para quem tem sessão;
- o perfil do estudante passa a ter `areasInteresse` (ids) a ler e a gravar;
- vetor novo `TipoVetor.INTERESSES` por estudante: o texto são os nomes das áreas escolhidas, e fica pendente quando
  mudam.

## 8. Ecrãs (frontend)

- **Painel da vaga (estudante) e painel do candidato (empresa):** como na pré-visualização, mas com a notação da
  monografia. A tabela fica com os critérios CC01–CC05 (peso, Cᵢ, pontos), a linha **P**, a linha **S** e
  **Score = 0,6 × P + 0,4 × S = …**.
- **Excluído:** no lugar do anel aparece «Não cumpre os requisitos obrigatórios», com os motivos, e o botão Candidatar
  fica desligado.
- **Formulário da vaga:** secção «Requisitos obrigatórios» com «Só aceitar os cursos indicados», «Ano mínimo» e
  «Exigir a modalidade».
- **Perfil do estudante:** «Áreas que lhe interessam» (até 3, em fichas a escolher).
- **Lista de vagas e recomendações do estudante:** as não elegíveis não aparecem nas recomendações; na lista geral
  levam o selo «Não cumpre».
- **Candidatos (empresa):** os não elegíveis aparecem no fim, sem percentagem, com o motivo.

## 9. Restrições

- **Ficheiros por gravar do utilizador:** `CalculadoraCompatibilidade.java`, `CompetenciaPedida.java`,
  `VagaService.java` e `application.yaml` têm alterações por gravar no `main`, e este trabalho mexe nos quatro.
  Antes de juntar o ramo, o utilizador grava-as ou descarta-as. Nunca se mexe nelas sem lhe perguntar.
- **Testes:** os da compatibilidade são reescritos para o modelo novo. A Tabela 9 da monografia (O1 = 88,7;
  O2 = 78,9) entra como teste da calculadora com esses Cᵢ e S.
- **Recalcular depois da migração:** as compatibilidades das candidaturas ativas recalculam-se uma vez depois da
  migração, porque os valores mudam. O mecanismo fica à escolha de quem constrói.
- **Documentação:** atualizar `docs/api/ia.md`, `docs/api/vagas.md`, o perfil do estudante, 02, 03, 04 e 07, e a
  linha do histórico no README.

## 10. Fica para quem constrói

- Os nomes internos das classes e dos campos, desde que a API do §6 se mantenha.
- O mecanismo do recálculo único.
- O texto exato das explicações, no tom da pré-visualização.
