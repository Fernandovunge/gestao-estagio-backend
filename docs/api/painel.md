# Painel da coordenação — `/api/painel/coordenacao` (Fase 3)

[← Guia da API](README.md)

**Acesso:** ADMIN, INSTITUICAO. Todos os números do painel num só pedido, calculados com consultas agregadas (não um pedido por estudante).

```json
{
  "anoLetivo": { "id": 1, "designacao": "2026/2027", "…": "…", "etapaAtual": "CANDIDATURAS", "diasAteFimEtapa": 31 },
  "totais": { "cursosAtivos": 4, "empresas": 12, "empresasAprovadas": 9 },
  "candidaturas": { "porAnalisar": 29, "emEntrevista": 8, "comOferta": 26, "confirmadas": 21 },
  "pendentes": { "cartasPorValidar": 2, "estagiosSemOrientador": 3, "pedidosInterrupcao": 1 },
  "porCurso": [ { "cursoId": 1, "nome": "Engenharia Informática", "estudantes": 92, "aptos": 70, "candidaturas": 48, "estagios": 12, "estagiosPorTipo": { "empresa": 9, "interno": 1, "externo": 2 } } ],
  "cabecalho": { "estudantes": 180, "empresasParceiras": 9, "orientadores": 14 },
  "resumo": { "comEstagio": 104, "estudantes": 178, "taxa": 58.4, "notaMedia": 14.6, "concluidos": 21, "meta": 80,
              "metaData": "2026-12-31", "diferencaAnoAnterior": 12, "anoAnterior": "2025/2026",
              "frase": "Mais 12 estudantes com estágio do que no ano passado, na mesma data. Faltam 39 estudantes para a meta de 80%." },
  "prazo": { "tipo": "CANDIDATURAS", "data": "2026-12-31", "emCurso": true, "dias": 10, "numero": 74 },
  "colocacaoPorCurso": [ { "cursoId": 1, "nome": "Engenharia Informática", "comEstagio": 60, "estudantes": 92, "taxa": 65.2 } ],
  "estudantesPorEmpresa": [ { "empresaId": 4, "nome": "Kianda Tech", "interna": false, "externa": false, "estudantes": 18 } ],
  "outrasEmpresas": 11, "outrosEstudantes": 23,
  "orientadores": { "top": [ { "orientadorId": 7, "nome": "Prof. Ana Lopes", "departamento": "Informática", "estagiarios": 9 } ],
                    "semOrientador": 3, "limite": 8 },
  "melhorDesempenho": [ { "empresaId": 4, "nome": "Kianda Tech", "concluidos": 6, "notaMedia": 16.2 } ],
  "percurso": { "semCandidatura": 8, "aCandidatar": 0, "emPreparacao": 0, "aDecorrer": 9, "concluidosSemNota": 2, "avaliados": 4 }
}
```

| Campo | Cálculo |
|---|---|
| `anoLetivo` | O ano ativo, como em [anos-letivos](anos-letivos.md); `null` se não houver |
| `candidaturas` | Candidaturas submetidas dentro do ano letivo ativo (sem ano: todas), por estado `SUBMETIDA`, `EM_ENTREVISTA`, `APROVADA`, `CONFIRMADA` |
| `pendentes.cartasPorValidar` | Documentos `PENDENTE` (tipos que exigem validação) |
| `pendentes.estagiosSemOrientador` | Estágios `EM_PREPARACAO` ou `EM_CURSO` sem orientador |
| `pendentes.pedidosInterrupcao` | Pedidos de interrupção abertos dos estudantes da instituição |
| `totais.empresas` | Todas as empresas registadas (e as aprovadas) |
| `porCurso` | Cursos ativos. `estudantes`: com conta ativa; `aptos`: mesma regra de `podeCandidatar` (um documento `PENDENTE` ou `VALIDADO` de cada tipo obrigatório e ativo); `candidaturas`: como acima; `estagios`: todos os estágios não interrompidos **criados no ano letivo**, venham ou não de uma candidatura (desde 2026-12-20; antes só contava os de candidaturas); `estagiosPorTipo`: os mesmos, divididos em `empresa` (numa empresa parceira), `interno` e `externo` — `estagios` é a soma. Cada número abre uma lista que mostra exatamente os que contou (ver [estudantes](estudantes.md), [candidaturas](candidaturas.md#lista-da-instituição--get-apicandidaturas) e [estagios](estagios.md)) |

### Números do painel E4 (2026-12-21)

O ano é o ano letivo ativo, do primeiro dia às 00h00 ao dia a seguir ao último, em Luanda. Sem ano ativo, `resumo`, `prazo` e `percurso` são `null` e `colocacaoPorCurso`, `estudantesPorEmpresa` e `melhorDesempenho` vêm vazios.

| Campo | Cálculo | A lista que abre |
|---|---|---|
| `cabecalho.estudantes` | Contas de estudante ativas | [`/api/estudantes?ativos=true`](estudantes.md) |
| `cabecalho.empresasParceiras` | Empresas `APROVADA` | lista de empresas |
| `cabecalho.orientadores` | Orientadores da instituição | lista de orientadores |
| `resumo.comEstagio` | Estudantes do ano (conta ativa, curso e sem um estágio já concluído num ano anterior) com o estágio do ano: não interrompido e criado no ano ou, mesmo criado antes, ainda em preparação ou em curso; cada um conta uma vez | `/api/estudantes?comEstagio=true` |
| `resumo.estudantes` | Os estudantes do ano: `comEstagio` + os que não têm o estágio do ano | `comEstagio=true` + `semEstagio=true` |
| `resumo.taxa` | `comEstagio ÷ estudantes`, em %, com 1 casa; `null` sem estudantes | — |
| `resumo.notaMedia` | Média das avaliações `FECHADA` dos estágios confirmados no ano (como nas Estatísticas do ano) | — |
| `resumo.concluidos` | Estágios `CONCLUIDO` criados no ano | [`/api/estagios?estado=CONCLUIDO&de&ate`](estagios.md) |
| `resumo.meta`, `metaData` | A meta do ano letivo e a data efetiva ([anos-letivos](anos-letivos.md)) | — |
| `resumo.diferencaAnoAnterior`, `anoAnterior` | `comEstagio` menos os estudantes com estágio no ano anterior (o último que acabou antes do ativo) até à mesma data de há um ano; `null` sem ano anterior | — |
| `resumo.frase` | Regras fixas, por ordem: comparação com o ano anterior, quantos faltam para a meta, curso pelo menos 15 pontos abaixo da taxa geral, estágios sem orientador; no máximo 2. Sem nenhuma: «X de Y estudantes já têm estágio.» | — |
| `prazo` | O próximo prazo comum. `tipo`: `REGISTO_DOCUMENTACAO`, `CANDIDATURAS` ou `NOTAS_FECHADAS`. Etapa em curso (a que começou mais tarde, se houver sobreposição): o fim dela, `emCurso = true`. Entre etapas: o início da próxima, `emCurso = false`, `numero = null`. Depois das etapas, com `notasFechadasAte` no ano letivo e ainda não passada: esse dia, `emCurso = true`. Sem nada disto: `null` | — |
| `prazo.numero` | Registo: cartas por validar; Candidaturas: estudantes sem estágio; Notas fechadas: estudantes com o estágio concluído à espera da nota (`percurso.concluidosSemNota`) | a lista do número |
| `colocacaoPorCurso` | Por curso ativo: `comEstagio`, `estudantes` e `taxa`, com as regras do resumo | `/api/estudantes?cursoId&comEstagio=true` e `?cursoId&doAno=true` |
| `estudantesPorEmpresa` | As 5 empresas com mais estágios não interrompidos criados no ano (desempate pelo nome); `interna` e `externa` vêm do registo da empresa | `/api/estagios?empresaId&semInterrompidos=true&de&ate` |
| `outrasEmpresas`, `outrosEstudantes` | Quantas empresas ficaram de fora e a soma dos seus estágios | — |
| `orientadores.top` | Os 5 orientadores com mais estágios `EM_PREPARACAO` ou `EM_CURSO` (desempate pelo nome); `departamento` pode ser `null` | `/api/estagios?orientadorId&aDecorrer=true` |
| `orientadores.semOrientador` | O mesmo que `pendentes.estagiosSemOrientador` | `/api/estagios?semOrientador=true` |
| `orientadores.limite` | O limite da instituição ([instituicao](instituicao.md)); `null` sem limite | — |
| `percurso` | Onde estão os estudantes do ano (somam `resumo.estudantes`). Cada um conta pelo seu estágio do ano (há no máximo um não interrompido, `uk_estagio_ativo_estudante`): `emPreparacao`, `aDecorrer`, `concluidosSemNota` (concluído sem avaliação `FECHADA`), `avaliados` (com ela). Sem estágio: `aCandidatar` (com candidatura `SUBMETIDA`, `EM_ENTREVISTA` ou `APROVADA`) ou `semCandidatura` | estudantes `?semCandidatura=true` / `?aCandidatar=true`; estágios `?estado=EM_PREPARACAO\|EM_CURSO\|CONCLUIDO&avaliacao=pendente\|fechada&ultimo=true&de&ate` |
| `melhorDesempenho` | Até 5 empresas com avaliações `FECHADA` de estágios concluídos criados no ano, pela média (desc) e nome; `concluidos` são todos os concluídos do ano nessa empresa | `/api/estagios?empresaId&estado=CONCLUIDO&de&ate` |

## `GET /api/painel/coordenacao/empresas?termo=&page=0&size=6` — tabela «Empresas»

**Acesso:** ADMIN, INSTITUICAO. Página (`Page`) com as empresas que têm estágios **criados no ano letivo ativo** de estudantes da instituição, por número de estágios (desc) e nome. `termo` filtra o nome (contém, sem distinguir maiúsculas). 6 por página por omissão, no máximo 50. Sem ano letivo ativo, a página vem vazia.

```json
{ "content": [ { "empresaId": 4, "nome": "Kianda Tech", "interna": false, "externa": false, "estagios": 9, "aDecorrer": 5,
                 "concluidos": 3, "interrompidos": 1, "notaMedia": 13.4, "aprovados": 75.0, "faixas": [1, 1, 1, 1] } ],
  "totalElements": 15, "…": "…" }
```

| Campo | Cálculo | A lista que abre |
|---|---|---|
| `estagios` | Todos os estágios do ano nessa empresa | `/api/estagios?empresaId&de&ate` |
| `aDecorrer` | Em preparação ou em curso | `…&aDecorrer=true` |
| `concluidos`, `interrompidos` | Pelo estado | `…&estado=CONCLUIDO` / `INTERROMPIDO` |
| `notaMedia` | Média das avaliações `FECHADA`, 1 casa; `null` sem nenhuma | — |
| `aprovados` | % das avaliações fechadas com resultado `APROVADO`, 1 casa; `null` sem nenhuma | — |
| `faixas` | Notas fechadas por `floor(nota_final)`: 0–9, 10–13, 14–16, 17–20 | — |
