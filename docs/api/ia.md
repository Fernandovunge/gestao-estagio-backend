# Compatibilidade, recomendações e IA — Fase 3

[← Guia da API](README.md)

O sistema calcula a **compatibilidade** entre um estudante e uma vaga (0–100 %) **em três fases**
(secções 2.5.1 e 2.5.2, Tabelas 8 e 9): elegibilidade, pontuação ponderada P, semelhança semântica S e
Score = α × P + (1 − α) × S. Cada resposta traz a conta completa e a explicação de cada parte; o estudante recebe
ainda sugestões para subir. O estudante recebe **recomendações** de vagas; a empresa **ordena os candidatos** e vê o
detalhe de cada um. Desenho em
[`specs/2026-12-10-compatibilidade-tres-fases-design.md`](../superpowers/specs/2026-12-10-compatibilidade-tres-fases-design.md)
(o anterior, da Fase 3, em [`specs/2026-10-27-fase3-compatibilidade-ia-design.md`](../superpowers/specs/2026-10-27-fase3-compatibilidade-ia-design.md)).

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/vagas/recomendadas?page=0&size=10` | ESTUDANTE | Vagas abertas mais compatíveis comigo |
| GET | `/api/vagas/{id}/compatibilidade` | ESTUDANTE | Detalhe da compatibilidade com uma vaga |
| GET | `/api/candidaturas/{id}/compatibilidade` | estudante dono, empresa da vaga, INSTITUICAO, ADMIN, ORIENTADOR | Detalhe de uma candidatura |
| GET | `/api/candidaturas/empresa?ordenar=compatibilidade` | EMPRESA | Candidatos da maior para a menor compatibilidade ([candidaturas](candidaturas.md)) |
| PUT | `/api/vagas/{id}/competencias` | EMPRESA | Competências pedidas pela vaga ([vagas](vagas.md)) |
| PUT | `/api/vagas/{id}/cursos-alvo` | EMPRESA | Cursos a que a vaga se destina ([vagas](vagas.md)) |
| GET | `/api/areas-interesse` | qualquer sessão | A lista de áreas de interesse (critério CC04), por ordem alfabética |
| GET | `/api/ia/estado` | ADMIN, INSTITUICAO | Estado do serviço de IA e dos vetores |
| POST | `/api/ia/recalcular` | ADMIN | Recalcular todos os vetores |

## Como funciona (resumo)

1. Quando um perfil, CV, vaga ou curso muda, o vetor correspondente fica **pendente**.
2. Uma tarefa em segundo plano (a cada 10 s) envia os textos pendentes ao serviço Python
   (`gestao-estagios-ia`), que devolve os vetores; o texto do CV é extraído pelo Python na primeira vez.
3. Os vetores ficam no PostgreSQL (pgvector). O PostgreSQL calcula a semelhança; o Spring compõe a pontuação.
4. **Nenhum pedido de um utilizador espera pelo Python.** Se o Python estiver desligado, nada falha: a
   compatibilidade fica `A_CALCULAR` até o vetor ser calculado.
5. **Perfil do estudante (2026-12-16):** o vetor `ESTUDANTE`/`INTERESSES` é calculado logo depois de gravado (fora do
   pedido) e vai à frente na fila. Até ficar pronto, o vetor anterior do mesmo modelo continua a contar. Quando fica
   pronto, o estudante recebe o evento SSE `compatibilidade` ([notificações](notificacoes.md)).

Fluxo detalhado em [4. Fluxos](../04-fluxos.md#462-compatibilidade-e-recomendações-fase-3).

## As três fases

1. **Elegibilidade.** A vaga pode ter **requisitos obrigatórios** ([vagas](vagas.md)). Quem não os cumpre fica
   `elegivel: false`, com os `motivos`: vê a vaga, mas **não se pode candidatar** (422) e a vaga não entra nas
   recomendações. Uma competência obrigatória em falta **não exclui** (decisão de 2026-12-10): só baixa o CC02.

   | Requisito da vaga | Exclui quando |
   |---|---|
   | `soCursosIndicados` (usa os cursos-alvo) | O estudante não tem curso, ou o curso não está nos cursos-alvo. Sem cursos-alvo não exclui ninguém |
   | `anoMinimo` (1–5) | O estudante não indicou o ano, ou está num ano abaixo do mínimo |
   | `modalidadeExigida` | Vaga presencial ou híbrida e o estudante prefere remoto e não aceita deslocar-se |

2. **Pontuação ponderada P = Σ wᵢ × Cᵢ** (Tabela 8). Cada Cᵢ vai de 0 a 100.

   | Critério | Peso | Cᵢ | Conta 0 por falta de dados quando |
   |---|---|---|---|
   | CC01 Área de formação | 25 | Curso nos cursos-alvo → 100. Senão, semelhança entre o nome do curso e a área da vaga (escala abaixo). Sem curso → 0 | — |
   | CC02 Competências técnicas | 30 | Obrigatória vale 2 pontos, desejável 1. Com o nível pedido → tudo; abaixo do nível → metade; em falta → 0 | A vaga não tem competências |
   | CC03 Nível académico | 20 | Ano ≥ mínimo → 100; abaixo → 0. Vaga sem mínimo → 100 | O estudante não indicou o ano e a vaga não tem mínimo |
   | CC04 Interesses profissionais | 15 | Área da vaga igual a uma das áreas escolhidas (sem contar maiúsculas e acentos) → 100. Senão, semelhança entre as áreas escolhidas e a área da vaga | O estudante não escolheu áreas |
   | CC05 Localização e modalidade | 10 | Média de modalidade (igual 100; um lado híbrido 50; presencial × remoto 0) e localização (vaga remota ou mesma cidade 100; diferente 0). Com **aceita deslocar-se**, os zeros passam a 50 | Sem preferências no perfil |

   Os pesos são **fixos** (somam 100). Um critério sem dados vem com `avaliado: false`, **conta 0** e não reparte o peso
   (desde 2026-12-10, para a nota ser realista: um perfil vazio não pode parecer muito compatível). A explicação diz
   porquê, por exemplo «Conta 0 porque ainda não escolheu áreas.». Se a falta é da vaga (sem competências), conta 0
   para todos os candidatos e a explicação di-lo.

3. **Semelhança semântica S.** Cosseno entre o texto do estudante (curso, resumo, competências, idiomas, texto do CV)
   e o da vaga (título, descrição, requisitos, área, competências), passado a 0–100: 0,30 vale 0, 0,85 vale 100.
   O texto do CV só entra se o PDF **parecer um CV** (ver [Só um CV conta](#só-um-cv-conta)).
   **Só conta com texto do próprio estudante** (resumo, CV ou competências): só o nome do curso não chega. Sem isso
   → `avaliada: false` e S = 0. As **pistas** dizem que competências da vaga aparecem (ou não) no resumo e no
   CV; não são a conta do cosseno.

**Score = α × P + (1 − α) × S**, com α = 0,6. O que falta conta 0 (Cᵢ e S): o Score sobe à medida que o estudante
preenche o perfil. Pesos e α estão em `app.ia.criterios` e `app.ia.alfa` ([5. Instalação](../05-instalacao-e-configuracao.md)).

**Exemplo completo:** C = (100, 80, 100, 90, 80), S = 86.
P = 0,25×100 + 0,30×80 + 0,20×100 + 0,15×90 + 0,10×80 = **90,5**; Score = 0,6×90,5 + 0,4×86 = **88,7**.
(O2: C = (100, 60, 100, 70, 100), S = 72 → P = 83,5; Score = 78,9.)

## Formato da compatibilidade (`CompatibilidadeResponse`)

```json
{
  "estado": "CALCULADA",
  "compatibilidade": 89,
  "elegivel": true,
  "motivos": [],
  "formula": { "alfa": 0.6, "p": 90.5, "s": 86.0, "score": 88.7 },
  "criterios": [
    { "codigo": "CC01", "nome": "Área de formação", "peso": 25, "pesoEfetivo": 25.0, "avaliado": true,
      "valor": 100, "pontos": 25.0,
      "explicacao": "O curso Engenharia Informática está entre os cursos indicados pela empresa.", "detalhe": null },
    { "codigo": "CC02", "nome": "Competências técnicas", "peso": 30, "pesoEfetivo": 30.0, "avaliado": true,
      "valor": 80, "pontos": 24.0, "explicacao": "Possui 4 de 5 competências obrigatórias. Falta: Docker.",
      "detalhe": {
        "obrigatorias": { "total": 5, "possui": ["Git", "Java", "SQL", "Spring"], "faltam": ["Docker"] },
        "desejaveis":   { "total": 0, "possui": [], "faltam": [] },
        "abaixoDoNivel": []
      } },
    { "codigo": "CC03", "nome": "Nível académico", "…": "…" },
    { "codigo": "CC04", "nome": "Interesses profissionais", "…": "…" },
    { "codigo": "CC05", "nome": "Localização e modalidade", "…": "…" }
  ],
  "semantica": { "avaliada": true, "cosseno": 0.773, "valor": 86,
                 "explicacao": "O seu perfil e a descrição da vaga são muito semelhantes.",
                 "pistasTem": ["Java", "Spring"], "pistasFalta": ["Docker"] },
  "sugestoes": [
    { "texto": "Se tem Docker, acrescente-a às suas competências (nível 2 ou mais). Só se for verdade.", "ganho": 4 }
  ],
  "calculadoEm": "2026-12-10T10:00:00Z"
}
```

| Campo | Significado |
|---|---|
| `estado` | `CALCULADA` ou `A_CALCULAR` (vetores ainda não prontos: `compatibilidade`, `formula` e `semantica` vêm `null`, as listas vazias) |
| `compatibilidade` | O Score arredondado (0–100). `null` se não é elegível ou se não há nada avaliado |
| `elegivel`, `motivos` | Fase 1. Não elegível → `compatibilidade` e `formula` a `null` e nenhuma sugestão |
| `formula` | `alfa`, `p`, `s` e `score` sem arredondar (o ecrã mostra 1 casa) |
| `criterios[].pesoEfetivo`, `pontos` | Peso em percentagem (igual a `peso`, porque os pesos somam 100); `pontos` = pesoEfetivo × Cᵢ / 100 (somam P). Sem dados: `valor` 0 e `pontos` 0 |
| `criterios[].detalhe` | Só no CC02 |
| `sugestoes` | Só para o estudante; até 3, as que mais sobem primeiro. `ganho` em pontos de Score, ou `null` quando não se pode prever (pistas, que mexem em S). Todas terminam em «Só se for verdade.» |
| `explicacao`, `motivos` | Na 2.ª pessoa formal para o estudante («indicou», «o seu perfil»), na 3.ª para os outros («o estudante») |

---

## `GET /api/vagas/recomendadas` — Vagas recomendadas

**Acesso:** ESTUDANTE · **Parâmetros:** `page` (desde 0, padrão 0), `size` (1–50, padrão 10).

Só entram vagas abertas a candidaturas, como em `GET /api/vagas`: publicadas, de empresa aprovada e ativa, dentro do prazo, com um lugar livre e ainda sem candidatura do estudante.

```json
{
  "estado": "PRONTO",
  "itens": [ { "vaga": { "…": "VagaResponse" }, "compatibilidade": { "…": "CompatibilidadeResponse" } } ],
  "pagina": 0, "tamanho": 10, "total": 37,
  "aAtualizar": false
}
```

`aAtualizar` é `true` quando o perfil mudou há menos de 2 minutos e o vetor novo ainda não está pronto (só com a IA
ligada): a lista usa o vetor anterior e o frontend mostra «A atualizar a compatibilidade com o seu perfil…» até chegar
o evento `compatibilidade`.

| `estado` | Quando | `itens` |
|---|---|---|
| `PRONTO` | O perfil já foi processado (ou está a ser recalculado e há o vetor anterior) | Vagas **abertas** a que ainda não se candidatou **e cujos requisitos obrigatórios cumpre**, da mais para a menos compatível (empate: publicada mais recentemente primeiro). Considera as 100 mais próximas no texto |
| `A_CALCULAR` | O perfil ainda não tem nenhum vetor do modelo atual (primeira vez, ou outro modelo) | `[]` |
| `JA_CONFIRMOU` | O estudante já confirmou um estágio | `[]` |

**Erros:** 400 `O tamanho da página deve estar entre 1 e 50.` · 400 `A página não pode ser negativa.`

## `GET /api/vagas/{id}/compatibilidade` — Compatibilidade com uma vaga

**Acesso:** ESTUDANTE. A vaga tem de estar **aberta** ou ter uma candidatura do próprio estudante.
**Erros:** 404 `Vaga não encontrada.`

## `GET /api/candidaturas/{id}/compatibilidade` — Compatibilidade de uma candidatura

**Acesso:** quem pode ver a candidatura (`GET /api/candidaturas/{id}`); os outros recebem 404.
Calculada no momento. Se o valor ou a elegibilidade mudaram, em qualquer estado da candidatura, os valores guardados
(`candidatura.compatibilidade` e `candidatura.elegivel`, usados para ordenar) são atualizados.

## `GET /api/areas-interesse` — Áreas de interesse

**Acesso:** qualquer sessão · **Resposta:** `[{ "id": 1, "nome": "Arquitetura" }, …]`, por ordem alfabética.
O estudante escolhe até 3 no perfil ([perfil do estudante](perfil-estudante.md)).

## Recálculo no arranque

As candidaturas com `elegivel` por preencher (as marcadas pela V34 e pela V36) são calculadas uma vez quando o backend
arranca (`RecalculoInicial`); o log diz quantas. Depois não encontra mais nenhuma.

## `GET /api/ia/estado` — Estado da IA

**Acesso:** ADMIN, INSTITUICAO.

```json
{ "ligada": true, "servico": "DISPONIVEL", "modelo": "paraphrase-multilingual-MiniLM-L12-v2",
  "vetores": { "PENDENTE": 3, "ATUALIZADO": 120, "SEM_TEXTO": 2, "ERRO": 0 } }
```

| Campo | Valores |
|---|---|
| `ligada` | `false` se `IA_CHAVE_SERVICO` não estiver definida no `.env` |
| `servico` | `DISPONIVEL`, `INDISPONIVEL` (não respondeu em 2 s) ou `DESLIGADO` |
| `vetores` | `ERRO` = falhou 5 vezes por causa dos dados (ver `vetor_ia.ultimo_erro`); o Python desligado **não** conta como falha |

## `POST /api/ia/recalcular` — Recalcular tudo

**Acesso:** ADMIN · **Resposta:** 202 `{ "marcados": 245 }`. Marca todos os estudantes, vagas e cursos
como pendentes; a tarefa em segundo plano recalcula-os. Usar depois de trocar de modelo.

## Como testar

1. Arrancar o serviço Python (ver [5. Instalação](../05-instalacao-e-configuracao.md#55-serviço-de-ia-python))
   e definir a mesma `IA_CHAVE_SERVICO` no `.env` do backend.
2. Estudante: preencher perfil, competências e CV. Empresa: criar a vaga, definir competências e publicar.
3. `GET /api/ia/estado` até `PENDENTE` ser 0 (alguns segundos).
4. `GET /api/vagas/recomendadas` com o token do estudante.

Teste automático completo: `bash scripts/e2e-fase3.sh`.

## Só um CV conta

Desde 2026-12-12 o serviço de IA (`POST /v1/cv/texto`) diz se o PDF enviado como CV parece mesmo um CV.
Quando não parece (ex.: um orçamento), o texto não entra no vetor do estudante nem nas pistas, e S fica como se
não houvesse CV. Têm de passar as duas provas:

1. **Sentido:** média dos 2 exemplos de CV mais parecidos − média dos 2 exemplos de outros documentos ≥ **0,04**
   (`margem`; exemplos em `gestao-estagios-ia/app/verificador_cv.py`).
2. **Sinais:** pelo menos **3** de: contacto, perfil, formação, experiência, competências, idiomas, email, telefone.

Resposta do Python: `{"texto","paginas","legivel","pareceCv","margem","sinais"}`. O resultado fica em
`estudante.cv_parece_cv`; o estudante vê o estado em `cvEstado` no seu perfil
([perfil-estudante.md](perfil-estudante.md)). A empresa continua a ver o CV, mas não este estado.
