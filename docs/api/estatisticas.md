# Estatísticas do ano letivo — `/api/estatisticas` (Fase 7 A)

[← Guia da API](README.md)

Números para avaliar **como correu um ano letivo**: colocação por curso, tempo até ao estágio, funil das candidaturas, empresas, notas, horas e interrupções. Calculados no momento, com consultas agregadas sobre as datas do ano letivo (sem tabelas próprias).

## `GET /api/estatisticas/coordenacao?anoLetivoId={id}`

**Acesso:** ADMIN, INSTITUICAO. Só dados da instituição de quem pede. O ADMIN usa a INSUTEC (a instituição por omissão), como nos outros painéis: um ano letivo de outra instituição dá 404 também ao ADMIN.

| Parâmetro | Obrigatório | Efeito |
|---|---|---|
| `anoLetivoId` | não | Sem ele: o ano ativo. Sem ano ativo → `200` com `anoLetivo: null` e o resto a zero |

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Ano letivo não encontrado.` | O ano não existe ou é de outra instituição |
| 403 | — | Outros papéis |

**Período:** do primeiro dia do ano letivo às 00:00 ao último às 24:00, **em Luanda**. Uma candidatura às 23:59 de 31/08 em Luanda (22:59 UTC) é do ano anterior.

### Resposta `200 OK`

```json
{
  "anoLetivo": { "id": 3, "designacao": "2026/2027", "inicio": "2026-09-01", "fim": "2027-07-31" },
  "resumo": { "procuraram": 214, "colocados": 168, "taxaColocacao": 78.5, "diasAteEstagio": 23,
              "notaMedia": 14.6, "interrupcoes": 7, "taxaInterrupcao": 4.2 },
  "porCurso": [ { "cursoId": 1, "nome": "Engenharia Informática", "procuraram": 92, "colocados": 79,
                  "taxaColocacao": 85.9, "diasAteEstagio": 18, "notaMedia": 15.1, "interrupcoes": 2 } ],
  "funil": { "submetidas": 612, "entrevista": 281, "oferta": 190, "confirmadas": 149, "externosAprovados": 19 },
  "empresas": { "total": 63, "top": [ { "empresaId": 4, "nome": "Tech Angola", "externa": false, "estagiarios": 14, "notaMedia": 15.4 } ] },
  "notas": { "concluidos": 151, "aprovados": 142, "taxaAprovacao": 94.0,
             "distribuicao": [ { "de": 0.0, "ate": 9.9, "total": 9 }, { "de": 10.0, "ate": 11.9, "total": 16 } ] },
  "horas": { "medianaValidadas": 212.0, "abaixo80": 3, "registos": 4120, "devolvidos": 280, "taxaDevolvidos": 6.8 },
  "interrupcoesPorOrigem": { "estudante": 4, "empresa": 2, "coordenacao": 1 }
}
```

Percentagens com 1 casa decimal. Percentagens, medianas e médias são `null` quando não há dados (ex.: nenhum estudante procurou → `taxaColocacao: null`).

### Como se conta cada número

| Campo | Regra |
|---|---|
| `procuraram` | Estudantes distintos com uma candidatura submetida **ou** um pedido de estágio externo (exceto `CANCELADO`) no período. Por curso: o curso atual do estudante |
| `colocados` | Dos que procuraram, os que têm um estágio (normal ou externo, qualquer estado) **confirmado no período, depois da primeira procura** (um estágio anterior — ex.: interrompido, antes de voltar a procurar — não conta) |
| `taxaColocacao` | `colocados ÷ procuraram × 100` |
| `diasAteEstagio` | Mediana dos dias (Luanda) entre a primeira procura do período e a confirmação do primeiro estágio a seguir; arredondada às unidades |
| `porCurso` | Cursos ativos e, para anos passados, os desativados entretanto que têm dados no período. Estudantes sem curso contam só no resumo |
| Estágios do ano | Os confirmados no período, de estudantes da instituição: base de `empresas`, `notas`, `horas` e interrupções |
| `funil` | Candidaturas submetidas no período e quantas chegaram (pelo histórico ou pelo estado atual) a entrevista, oferta (`APROVADA`) e confirmação. Cada nível conta também as que passaram aos seguintes: o funil nunca sobe. `externosAprovados`: pedidos externos `APROVADO` feitos no período |
| `empresas` | `total`: empresas distintas dos estágios do ano. `top`: as 10 com mais estagiários (desempate pelo nome), com a nota média das avaliações fechadas; `externa` = empresa de um estágio externo |
| `notas` | Avaliações `FECHADA` dos estágios do ano (uma `REABERTA` não conta): `aprovados` = `resultado APROVADO`; distribuição pela parte inteira da nota em `<10`, 10–11, 12–13, 14–15, 16–17, 18–20 (os seis intervalos sempre presentes) |
| `horas` | Mediana das horas validadas das avaliações fechadas e quantas ficaram abaixo das 80 h; registos diários dos estágios do ano e quantos estão `DEVOLVIDO` |
| `interrupcoes` | Estágios do ano `INTERROMPIDO`; `taxaInterrupcao` sobre os estágios do ano. Por origem: a do último pedido de interrupção `ACEITE` — estudante; empresa ou supervisor → empresa; restantes ou sem pedido → coordenação |

Mudar as datas de um ano letivo muda os números desse ano.

### Como testar

`bash scripts/e2e-estatisticas.sh` (15 passos, base temporária, email desligado).

## Empresas do ano escolhido (2026-12-22)

A resposta traz também, para o ano escolhido (os mesmos números do antigo «Hoje», agora nas Estatísticas):
- `estudantesPorEmpresa`, `outrasEmpresas`, `outrosEstudantes` — as 5 empresas com mais estágios criados no ano (sem os interrompidos); o resto soma-se nos `outras*`. Abrem `/api/estagios?empresaId&semInterrompidos&de&ate` com as datas desse ano.
- `melhorDesempenho` — até 5 empresas pela nota final média das avaliações fechadas dos estágios do ano.

`empresas` (o top antigo) mantém-se para a exportação CSV.

A tabela `GET /api/painel/coordenacao/empresas` aceita `anoLetivoId` (sem ele, o ano ativo; de outra instituição, 404).

## Notas em faixas (2026-12-22)

`notas.faixas` — as avaliações fechadas do ano pela parte inteira da nota final: `[0–9, 10–13, 14–16, 17–20]`, as mesmas faixas (e cores, no frontend) da tabela das empresas. `notas.distribuicao` (os seis intervalos) mantém-se para a exportação CSV.
