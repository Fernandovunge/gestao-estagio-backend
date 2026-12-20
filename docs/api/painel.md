# Painel da coordenação — `/api/painel/coordenacao` (Fase 3)

[← Guia da API](README.md)

**Acesso:** ADMIN, INSTITUICAO. Todos os números do painel num só pedido, calculados com consultas agregadas (não um pedido por estudante).

```json
{
  "anoLetivo": { "id": 1, "designacao": "2026/2027", "…": "…", "etapaAtual": "CANDIDATURAS", "diasAteFimEtapa": 31 },
  "totais": { "cursosAtivos": 4, "empresas": 12, "empresasAprovadas": 9 },
  "candidaturas": { "porAnalisar": 29, "emEntrevista": 8, "comOferta": 26, "confirmadas": 21 },
  "pendentes": { "cartasPorValidar": 2, "estagiosSemOrientador": 3, "pedidosInterrupcao": 1 },
  "porCurso": [ { "cursoId": 1, "nome": "Engenharia Informática", "estudantes": 92, "aptos": 70, "candidaturas": 48, "estagios": 12, "estagiosPorTipo": { "empresa": 9, "interno": 1, "externo": 2 } } ]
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
