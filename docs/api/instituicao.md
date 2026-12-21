# Definições da instituição

`/api/instituicao/definicoes` — o que a coordenação define para toda a instituição (vale para todos os anos letivos).

| Método | Quem | O quê |
|---|---|---|
| GET | ADMIN, INSTITUICAO | Lê as definições da instituição do autor |
| PUT | INSTITUICAO | Grava-as |

```json
{ "limiteEstagiariosOrientador": 15 }
```

- `limiteEstagiariosOrientador` (opcional, 1–99): máximo de estágios em preparação e em curso por orientador. O painel da coordenação marca a vermelho quem passa dele. `null` = sem limite.

## Erros

| Código | Mensagem |
|---|---|
| 400 | `O máximo de estagiários por orientador tem de estar entre 1 e 99.` |
