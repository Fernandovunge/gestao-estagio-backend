# Falhas em segundo plano — `/api/admin/falhas`

[← Guia da API](README.md)

As tarefas que correm sozinhas (cálculo da IA, início/fim dos estágios, prazos das atividades, fila de email)
registam aqui o que falha, para o ADMIN corrigir a causa sem ler os logs. Migração **V20** (`falha_sistema`).

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/admin/falhas?resolvidas=false` | ADMIN | Falhas em aberto, a mais recente primeiro (por `ultimaEm`) |
| GET | `/api/admin/falhas?resolvidas=true` | ADMIN | Falhas resolvidas nos últimos 30 dias |
| POST | `/api/admin/falhas/{id}/resolver` | ADMIN | Marca como resolvida → 204 |

```json
[
  { "id": 7, "tipo": "IA_VETOR", "descricao": "Vetor do estudante Eunice Lopes",
    "mensagem": "HTTP 422: texto inválido", "ocorrencias": 1,
    "primeiraEm": "2026-11-16T10:00:00Z", "ultimaEm": "2026-11-16T10:00:00Z",
    "resolvidaEm": null, "resolvidaPor": null }
]
```

`resolvidaPor` é o nome de quem resolveu; `null` numa resolvida significa **resolvida automaticamente**.

## Tipos

| Tipo | Quando | Chave |
|---|---|---|
| `IA_VETOR` | Um vetor esgota as tentativas e fica em `ERRO` | `estudante:<id>`, `vaga:<id>`, `vaga_area:<id>`, `curso:<id>` |
| `IA_LOTE` | Uma volta inteira do cálculo de vetores falha (erro da base, resposta inesperada do modelo) | `lote` |
| `IA_INDISPONIVEL` | O serviço de IA não responde há **30 min** seguidos; **resolve-se sozinha** na primeira volta bem-sucedida (também logo depois de um reinício) | `servico` |
| `ESTAGIO_TRANSICAO` | O início ou o fim automático de um estágio falha | `estagio:<id>` |
| `ATIVIDADE_PRAZO` | O fecho do prazo de uma atividade falha (ou todos os prazos de uma vez) | `atividade:<id>` / `prazos` |
| `EMAIL` | Um email de aviso esgota as 3 tentativas | `notificacao:<id>` |
| `RELATORIO_SEMANAL` | O relatório semanal de uma empresa não foi posto na fila (o envio em si falha como `EMAIL`) | `empresa:<id>` |

## Regras

- A mesma falha (tipo + chave) **em aberto** é uma só linha: as repetições sobem `ocorrencias` e atualizam
  `ultimaEm` e `mensagem`. Depois de resolvida, uma nova ocorrência abre uma linha nova.
- A mensagem é guardada sem caracteres de controlo e cortada a 500 caracteres (descrição a 200).
- O registo corre numa transação própria e nunca rebenta a tarefa que falhou.
- **Aviso `FALHA_SISTEMA`** (sino + email) a todos os ADMIN ativos quando aparece uma falha nova, no máximo
  **um por tipo por hora**; link `/admin/servicos`. As falhas `EMAIL` só vão para o sino, e um aviso
  `FALHA_SISTEMA` cujo email falha não cria outra falha (sem ciclo).
- As resolvidas há mais de 90 dias são apagadas de madrugada.

## Erros

| Código | Quando |
|---|---|
| 404 | Falha inexistente |
| 409 | `Esta falha já foi resolvida.` |
| 403 | Outro papel que não ADMIN |
