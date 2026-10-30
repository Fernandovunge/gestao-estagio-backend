# Painel da coordenação — `/api/painel/coordenacao` (Fase 3)

[← Guia da API](README.md)

**Acesso:** ADMIN, INSTITUICAO. Todos os números do painel num só pedido, calculados com consultas agregadas (não um pedido por estudante).

```json
{
  "anoLetivo": { "id": 1, "designacao": "2026/2027", "…": "…", "etapaAtual": "CANDIDATURAS", "diasAteFimEtapa": 31 },
  "totais": { "cursosAtivos": 4, "empresas": 12, "empresasAprovadas": 9 },
  "candidaturas": { "porAnalisar": 29, "emEntrevista": 8, "comOferta": 26, "confirmadas": 21 },
  "pendentes": { "inconsistencias": 2, "declaracoesPorCarregar": 73, "cartasPorValidar": 2, "estagiosSemOrientador": 3 },
  "porCurso": [ { "cursoId": 1, "nome": "Engenharia Informática", "estudantes": 92, "aptos": 70, "candidaturas": 48, "estagios": 12 } ]
}
```

| Campo | Cálculo |
|---|---|
| `anoLetivo` | O ano ativo, como em [anos-letivos](anos-letivos.md); `null` se não houver |
| `candidaturas` | Candidaturas submetidas dentro do ano letivo ativo (sem ano: todas), por estado `SUBMETIDA`, `EM_ENTREVISTA`, `APROVADA`, `CONFIRMADA` |
| `pendentes.inconsistencias` | Documentos `CONTESTADO` |
| `pendentes.declaracoesPorCarregar` | Para cada tipo do INSUTEC obrigatório e ativo, os estudantes com conta ativa sem documento desse tipo (soma) |
| `pendentes.cartasPorValidar` | Documentos `PENDENTE` (tipos que exigem validação) |
| `pendentes.estagiosSemOrientador` | Estágios `EM_PREPARACAO` ou `EM_CURSO` sem orientador |
| `totais.empresas` | Todas as empresas registadas (e as aprovadas) |
| `porCurso` | Cursos ativos. `estudantes`: com conta ativa; `aptos`: mesma regra de `podeCandidatar` (um documento `PENDENTE` ou `VALIDADO` de cada tipo obrigatório e ativo); `candidaturas`: como acima; `estagios`: não interrompidos, de candidaturas do ano letivo |
