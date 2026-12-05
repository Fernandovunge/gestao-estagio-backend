# Compatibilidade, recomendações e IA — Fase 3

[← Guia da API](README.md)

O sistema calcula a **compatibilidade** entre um estudante e uma vaga (0–100 %), explicada em quatro
componentes. O estudante recebe **recomendações** de vagas; a empresa **ordena os candidatos** e vê o detalhe
de cada um. Desenho completo em [`specs/2026-10-27-fase3-compatibilidade-ia-design.md`](../superpowers/specs/2026-10-27-fase3-compatibilidade-ia-design.md).

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/vagas/recomendadas?page=0&size=10` | ESTUDANTE | Vagas abertas mais compatíveis comigo |
| GET | `/api/vagas/{id}/compatibilidade` | ESTUDANTE | Detalhe da compatibilidade com uma vaga |
| GET | `/api/candidaturas/{id}/compatibilidade` | estudante dono, empresa da vaga, INSTITUICAO, ADMIN, ORIENTADOR | Detalhe de uma candidatura |
| GET | `/api/candidaturas/empresa?ordenar=compatibilidade` | EMPRESA | Candidatos da maior para a menor compatibilidade ([candidaturas](candidaturas.md)) |
| PUT | `/api/vagas/{id}/competencias` | EMPRESA | Competências pedidas pela vaga ([vagas](vagas.md)) |
| PUT | `/api/vagas/{id}/cursos-alvo` | EMPRESA | Cursos a que a vaga se destina ([vagas](vagas.md)) |
| GET | `/api/ia/estado` | ADMIN, INSTITUICAO | Estado do serviço de IA e dos vetores |
| POST | `/api/ia/recalcular` | ADMIN | Recalcular todos os vetores |

## Como funciona (resumo)

1. Quando um perfil, CV, vaga ou curso muda, o vetor correspondente fica **pendente**.
2. Uma tarefa em segundo plano (a cada 10 s) envia os textos pendentes ao serviço Python
   (`gestao-estagios-ia`), que devolve os vetores; o texto do CV é extraído pelo Python na primeira vez.
3. Os vetores ficam no PostgreSQL (pgvector). O PostgreSQL calcula a semelhança; o Spring compõe a pontuação.
4. **Nenhum pedido de um utilizador espera pelo Python.** Se o Python estiver desligado, nada falha: a
   compatibilidade fica `A_CALCULAR` até o vetor ser calculado.

Fluxo detalhado em [4. Fluxos](../04-fluxos.md#462-compatibilidade-e-recomendações-fase-3).

## Formato da compatibilidade (`CompatibilidadeResponse`)

```json
{
  "estado": "CALCULADA",
  "compatibilidade": 85,
  "componentes": [
    { "chave": "SEMANTICA", "nome": "Semelhança semântica", "peso": 50, "avaliado": true,
      "percentagem": 88, "explicacao": "O teu perfil e a descrição da vaga são muito semelhantes." },
    { "chave": "COMPETENCIAS", "nome": "Competências", "peso": 30, "avaliado": true,
      "percentagem": 80, "explicacao": "Possui 4 de 5 competências obrigatórias. Falta: Docker.",
      "detalhe": {
        "obrigatorias": { "total": 5, "possui": ["Git", "Java", "SQL", "Spring"], "faltam": ["Docker"] },
        "desejaveis":   { "total": 0, "possui": [], "faltam": [] },
        "abaixoDoNivel": [ { "nome": "SQL", "nivelPedido": 4, "nivelEstudante": 3 } ]
      } },
    { "chave": "ACADEMICO", "nome": "Alinhamento académico", "peso": 10, "avaliado": true,
      "percentagem": 100, "explicacao": "O curso Engenharia Informática está entre os cursos indicados pela empresa." },
    { "chave": "PREFERENCIAS", "nome": "Preferências de trabalho", "peso": 10, "avaliado": true,
      "percentagem": 75, "explicacao": "Híbrida em Luanda; preferes Remoto, mas aceitas deslocar-te." }
  ],
  "calculadoEm": "2026-10-27T10:00:00Z"
}
```

| Campo | Significado |
|---|---|
| `estado` | `CALCULADA` ou `A_CALCULAR` (vetores ainda não prontos: `compatibilidade` é `null` e `componentes` vem vazio) |
| `compatibilidade` | Média ponderada das componentes **avaliadas**, arredondada (0–100). `null` se nenhuma foi avaliada |
| `avaliado` | `false` quando falta informação (ex.: vaga sem competências). O peso dessa componente é redistribuído pelas outras |
| `detalhe` | Só em `COMPETENCIAS` |
| `explicacao` | Na 2.ª pessoa para o estudante ("o teu perfil"), na 3.ª para os outros ("o perfil do estudante") |

### Regras de cada componente

| Componente | Peso | Regra |
|---|---|---|
| Semelhança semântica | 50 | Semelhança (cosseno) entre o texto do estudante (curso, resumo, competências, idiomas, texto do CV) e o da vaga (título, descrição, requisitos, área, competências). 0,30 vale 0 %, 0,85 vale 100 %. Sem texto no perfil → não avaliada |
| Competências | 30 | Obrigatória vale 2 pontos, desejável 1. Tem com o nível pedido → tudo; tem abaixo do nível → metade; não tem → 0. Vaga sem competências → não avaliada |
| Alinhamento académico | 10 | Sem curso no perfil → 0 %. Curso nos cursos-alvo → 100 %. Senão, semelhança entre o nome do curso e a área da vaga |
| Preferências de trabalho | 10 | Média de modalidade (igual 100; um lado híbrido 50; presencial × remoto 0) e localização (vaga remota ou mesma cidade 100; diferente 0). Com **aceita deslocar-se**, os zeros passam a 50 |

Pesos e escala estão em `app.ia` ([5. Instalação](../05-instalacao-e-configuracao.md)).

---

## `GET /api/vagas/recomendadas` — Vagas recomendadas

**Acesso:** ESTUDANTE · **Parâmetros:** `page` (desde 0, padrão 0), `size` (1–50, padrão 10).

Só entram vagas abertas a candidaturas, como em `GET /api/vagas`: publicadas, de empresa aprovada e ativa, dentro do prazo, com um lugar livre e ainda sem candidatura do estudante.

```json
{
  "estado": "PRONTO",
  "itens": [ { "vaga": { "…": "VagaResponse" }, "compatibilidade": { "…": "CompatibilidadeResponse" } } ],
  "pagina": 0, "tamanho": 10, "total": 37
}
```

| `estado` | Quando | `itens` |
|---|---|---|
| `PRONTO` | O perfil já foi processado | Vagas **abertas** a que ainda não se candidatou, da mais para a menos compatível (empate: publicada mais recentemente primeiro). Considera as 100 mais próximas no texto |
| `A_CALCULAR` | O perfil ainda não foi processado (ou o Python está desligado e o perfil mudou) | `[]` |
| `JA_CONFIRMOU` | O estudante já confirmou um estágio | `[]` |

**Erros:** 400 `O tamanho da página deve estar entre 1 e 50.` · 400 `A página não pode ser negativa.`

## `GET /api/vagas/{id}/compatibilidade` — Compatibilidade com uma vaga

**Acesso:** ESTUDANTE. A vaga tem de estar **aberta** ou ter uma candidatura do próprio estudante.
**Erros:** 404 `Vaga não encontrada.`

## `GET /api/candidaturas/{id}/compatibilidade` — Compatibilidade de uma candidatura

**Acesso:** quem pode ver a candidatura (`GET /api/candidaturas/{id}`); os outros recebem 404.
Calculada no momento. Se mudou e a candidatura está ativa, o valor guardado (`candidatura.compatibilidade`,
usado para ordenar) é atualizado.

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
