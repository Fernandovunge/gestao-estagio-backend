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

## Logótipo

Um só logótipo para todo o sistema (2026-12-29, **V39**): aparece no menu lateral, na entrada e nas páginas públicas, no cabeçalho dos relatórios em PDF e na carta de estágio. Sem logótipo, o ecrã mostra o selo «IN» e os documentos só o nome da instituição. O logótipo que estava na configuração da carta passou para aqui.

| Método | Caminho | Quem | O quê |
|---|---|---|---|
| GET | `/api/publico/identidade` | todos (sem sessão) | `{ "logotipo": 42 }` — a versão do logótipo (muda a cada troca), ou `null` se não há |
| GET | `/api/publico/logotipo` | todos (sem sessão) | A imagem (PNG ou JPG), com `Cache-Control: max-age=2592000, public`; 404 se não há. O frontend pede `?v=<versão>`, por isso uma troca aparece logo |
| PUT | `/api/instituicao/logotipo` | INSTITUICAO | multipart `ficheiro`, PNG ou JPG até 1 MB; troca o anterior (o ficheiro antigo é apagado). Devolve `{logotipo}` |
| DELETE | `/api/instituicao/logotipo` | INSTITUICAO | Tira o logótipo e apaga o ficheiro. Devolve `{ "logotipo": null }` |

| Código | Mensagem |
|---|---|
| 422 | `O logótipo tem de ser uma imagem PNG ou JPG.` |
| 422 | `O ficheiro excede o limite de 1 MB.` |
