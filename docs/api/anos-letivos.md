# Ano letivo — `/api/anos-letivos` (Fase 3)

[← Guia da API](README.md)

Calendário do ano letivo: as datas de cada etapa. Usado pelo [painel da coordenação](painel.md) para saber em que etapa estamos. Nesta fase **não bloqueia** nada (por exemplo, não impede candidaturas fora da etapa).

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/anos-letivos` | ADMIN, INSTITUICAO | Todos, do mais recente para o mais antigo |
| GET | `/api/anos-letivos/atual` | ADMIN, INSTITUICAO | O ano ativo (404 `Não há um ano letivo ativo.`) |
| POST | `/api/anos-letivos` | ADMIN, INSTITUICAO | Criar (o primeiro da instituição fica logo ativo) |
| PUT | `/api/anos-letivos/{id}` | ADMIN, INSTITUICAO | Editar datas e designação |
| PATCH | `/api/anos-letivos/{id}/ativar` | ADMIN, INSTITUICAO | Ativar (desativa o anterior) |

## Etapas

| `tipo` | Nome |
|---|---|
| `REGISTO_DOCUMENTACAO` | Registo e documentação |
| `CANDIDATURAS` | Candidaturas |
| `PREPARACAO` | Preparação dos estágios |
| `ESTAGIOS` | Estágios |
| `RELATORIOS_AVALIACAO` | Relatórios e avaliação |

- Cada ano tem as cinco, uma de cada tipo, dentro das datas do ano e com início ≤ fim. Podem sobrepor-se.
- **Etapa atual:** a que contém hoje (data de Luanda); havendo várias, a que começou mais tarde. `diasAteFimEtapa` = dias de hoje até ao fim (0 no último dia). Ambos `null` se hoje não cai em nenhuma.

## Pedido (POST e PUT)

```json
{
  "designacao": "2026/2027",
  "inicio": "2026-09-15",
  "fim": "2027-07-31",
  "etapas": [
    { "tipo": "REGISTO_DOCUMENTACAO", "inicio": "2026-09-15", "fim": "2026-10-31" },
    { "tipo": "CANDIDATURAS", "inicio": "2026-10-01", "fim": "2026-11-30" },
    { "tipo": "PREPARACAO", "inicio": "2026-12-01", "fim": "2027-01-15" },
    { "tipo": "ESTAGIOS", "inicio": "2027-01-18", "fim": "2027-05-28" },
    { "tipo": "RELATORIOS_AVALIACAO", "inicio": "2027-06-01", "fim": "2027-07-31" }
  ],
  "metaColocacao": 80,
  "metaColocacaoData": null
}
```

- **Meta de colocação** (opcional): `metaColocacao` = percentagem de estudantes com estágio a atingir (1–100); `metaColocacaoData` = até quando, dentro do ano letivo. Sem data, vale o fim da etapa de candidaturas. O painel da coordenação compara a taxa de colocação com ela. Na resposta, `metaColocacaoData` é a data guardada (null sem dia escolhido, para o formulário não a fixar) e `metaDataEfetiva` a que vale.

## Resposta

```json
{
  "id": 1, "designacao": "2026/2027", "inicio": "2026-09-15", "fim": "2027-07-31", "ativo": true,
  "etapas": [ { "tipo": "CANDIDATURAS", "nome": "Candidaturas", "inicio": "2026-10-01", "fim": "2026-11-30" } ],
  "etapaAtual": "CANDIDATURAS",
  "diasAteFimEtapa": 31,
  "metaColocacao": 80,
  "metaColocacaoData": null,
  "metaDataEfetiva": "2026-11-30"
}
```

## Erros

| Código | Mensagem |
|---|---|
| 400 | `Escreva o ano letivo como 2026/2027.` · `Indique a data de início …` |
| 422 | `A meta de colocação tem de estar entre 1% e 100%.` · `A data da meta tem de ficar dentro do ano letivo.` |
| 404 | `Ano letivo não encontrado.` · `Não há um ano letivo ativo.` |
| 409 | `Já existe o ano letivo 2026/2027.` |
| 422 | `O ano letivo começa depois de terminar.` · `Falta a etapa "Estágios".` · `A etapa "Candidaturas" está repetida.` · `A etapa "Candidaturas" começa depois de terminar.` · `As datas da etapa "Candidaturas" têm de estar dentro do ano letivo.` |
