# Documentos do estudante

[← Guia da API](README.md)

Três partes:

1. **Tipos de documento** — a coordenação define que documentos existem (`/api/tipos-documento`).
2. **Envio pelo estudante** — um PDF por tipo (`/api/estudantes/me/documentos`).
3. **Validação pela coordenação** — fila, validação em lote e rejeição (`/api/documentos`).

Estados e regras completas em [4. Fluxos](../04-fluxos.md#45-documentos-envio-validação-e-rejeição).

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/tipos-documento` | Qualquer conta autenticada | Listar tipos |
| POST | `/api/tipos-documento` | ADMIN, INSTITUICAO | Criar tipo |
| PUT | `/api/tipos-documento/{id}` | ADMIN, INSTITUICAO | Editar tipo |
| PATCH | `/api/tipos-documento/{id}/ativar` · `/desativar` | ADMIN, INSTITUICAO | Ativar / desativar tipo |
| GET | `/api/estudantes/me/documentos` | ESTUDANTE | Os meus documentos por tipo |
| POST | `/api/estudantes/me/documentos/{tipoId}` | ESTUDANTE | Enviar ou substituir |
| DELETE | `/api/estudantes/me/documentos/{tipoId}` | ESTUDANTE | Apagar |
| GET | `/api/estudantes/me/documentos/{tipoId}/ficheiro` | ESTUDANTE | Descarregar o meu PDF |
| GET | `/api/estudantes/{id}/documentos` | ADMIN, INSTITUICAO, ORIENTADOR | Documentos de um estudante |
| GET | `/api/documentos/pendentes` | ADMIN, INSTITUICAO | Fila de pendentes (paginada) |
| GET | `/api/documentos/{id}/ficheiro` | ADMIN, INSTITUICAO, ORIENTADOR | Abrir o PDF de um documento |
| POST | `/api/documentos/validar` | ADMIN, INSTITUICAO | Validar em lote |
| POST | `/api/documentos/{id}/rejeitar` | ADMIN, INSTITUICAO | Rejeitar (ou reabrir um validado) |

---

## Parte 1 — Tipos de documento

### Formato de um tipo

```json
{
  "id": 1,
  "nome": "Declaração de frequência",
  "descricao": "Emitida pela secretaria no ano corrente.",
  "obrigatorio": true,
  "permiteValidacaoAutomatica": false,
  "visivelParaEmpresa": true,
  "ativo": true,
  "origem": "INSTITUICAO",
  "exigeValidacao": false
}
```

**Origem e validação** (Fase 3, entrega A — ver a Parte 4):

| Campo | Valores | Significado |
|---|---|---|
| `origem` | `ESTUDANTE` (por omissão) · `INSTITUICAO` | `INSTITUICAO` = emitido pelo INSUTEC: a coordenação carrega o PDF e o estudante só confirma |
| `exigeValidacao` | `true` (por omissão) · `false` | Só para `ESTUDANTE`. `false`: o documento conta como validado assim que o estudante o envia (ex.: BI). Para `INSTITUICAO` é sempre `false` |

No `POST`/`PUT`, os dois campos são opcionais (omitidos: valores por omissão ao criar; mantém-se o atual ao editar).
Mudar a `origem` de um tipo que já tem documentos: **422** `Não é possível mudar a origem de um tipo que já tem documentos.`

`permiteValidacaoAutomatica` existe para a futura verificação por IA e está sempre `false` por agora.

`visivelParaEmpresa` (Fase 2): as empresas veem os documentos deste tipo dos estudantes que se candidataram às suas vagas (ver [candidaturas](candidaturas.md#ver-o-candidato)). Usa-se, por exemplo, nas declarações de frequência e de notas. O BI e outros tipos pessoais ficam `false`.

### `GET /api/tipos-documento` — Listar

**Acesso:** qualquer conta autenticada. **Resposta `200 OK`:** lista (não paginada), por nome.
- O **ESTUDANTE** vê só os tipos **ativos**.
- Os restantes papéis veem **todos** (ativos e inativos).

### `POST /api/tipos-documento` — Criar

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nome` | texto | sim | Máx. 120. Único na instituição (sem distinguir maiúsculas) |
| `descricao` | texto | não | Máx. 500 |
| `obrigatorio` | booleano | sim | `true` = conta para as regras de candidatura e de início de estágio |
| `visivelParaEmpresa` | booleano | não | `true` = as empresas veem estes documentos dos seus candidatos. Omitido: `false` ao criar; mantém o valor atual ao editar |

```json
{ "nome": "Declaração de frequência", "descricao": "Emitida pela secretaria no ano corrente.", "obrigatorio": true }
```

**Resposta `201 Created`:** o tipo criado (ativo).

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O nome do tipo de documento é obrigatório.` / `O nome não pode exceder 120 caracteres.` / `A descrição não pode exceder 500 caracteres.` / `Indique se o documento é obrigatório.` | Validação |
| 409 | `Já existe um tipo de documento com este nome.` | Nome repetido |

### `PUT /api/tipos-documento/{id}` — Editar

Mesmo corpo do POST (`nome`, `descricao` e `obrigatorio` são substituídos; `visivelParaEmpresa` omitido mantém o valor). **Resposta `200 OK`.**

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Tipo de documento não encontrado.` | ID inexistente ou de outra instituição |
| 409 | `Já existe um tipo de documento com este nome.` | Nome de outro tipo |

### `PATCH /api/tipos-documento/{id}/ativar` e `/desativar`

**Corpo:** nenhum. **Resposta `200 OK`:** o tipo atualizado.
Um tipo **desativado** deixa de aparecer ao estudante e de contar para a completude e para a situação documental.
Os documentos já enviados desse tipo mantêm-se.

**Erro:** 404 `Tipo de documento não encontrado.`

---

## Parte 2 — Envio pelo estudante

### Formato de um documento (`DocumentoResponse`)

```json
{
  "id": 5,
  "tipoDocumentoId": 1,
  "tipoNome": "Declaração de frequência",
  "estado": "REJEITADO",
  "motivoRejeicao": "Documento ilegível, envie outra vez.",
  "submetidoEm": "2026-10-27T11:10:00Z",
  "validadoEm": "2026-10-27T12:00:00Z",
  "ficheiro": { "id": 12, "nomeOriginal": "frequencia.pdf", "tamanhoBytes": 52311, "criadoEm": "2026-10-27T11:10:00Z" }
}
```

- `estado`: `PENDENTE`, `VALIDADO` ou `REJEITADO`.
- `validadoEm`: data da última decisão da coordenação (validação **ou** rejeição); `null` se ainda não houve decisão.
- `motivoRejeicao`: só quando `REJEITADO`.

### `GET /api/estudantes/me/documentos` — Os meus documentos

**Acesso:** ESTUDANTE. **Resposta `200 OK`:** um item por **tipo ativo**, com o documento enviado ou `null`.

```json
[
  {
    "tipoDocumentoId": 2,
    "tipoNome": "Declaração com notas",
    "descricao": null,
    "obrigatorio": true,
    "documento": null
  },
  {
    "tipoDocumentoId": 1,
    "tipoNome": "Declaração de frequência",
    "descricao": "Emitida pela secretaria no ano corrente.",
    "obrigatorio": true,
    "documento": { "id": 5, "estado": "PENDENTE", "...": "..." }
  }
]
```

### `POST /api/estudantes/me/documentos/{tipoId}` — Enviar ou substituir

**Formato:** `multipart/form-data`, campo **`ficheiro`** (PDF ≤ 5 MB, mesmas regras do CV).

```bash
curl -X POST $API/estudantes/me/documentos/1 -H "Authorization: Bearer $TOKEN" \
  -F "ficheiro=@frequencia.pdf;type=application/pdf"
```

- Se ainda não havia documento deste tipo, cria-o.
- Se havia (PENDENTE ou REJEITADO), substitui o ficheiro, volta a **PENDENTE**, limpa o motivo e a decisão anterior, e atualiza `submetidoEm` (por isso volta ao fim da fila).

**Resposta `201 Created`:** `DocumentoResponse` com `estado: "PENDENTE"`.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O pedido contém dados em falta ou num formato inválido.` | Falta o campo `ficheiro` |
| 409 | `Os dados foram alterados por outro pedido. Atualize e tente novamente.` | A coordenação decidiu sobre o documento no mesmo instante |
| 413 | `O ficheiro excede o limite de 5 MB.` | Ficheiro grande |
| 422 | `O tipo de documento não existe ou está inativo.` | `tipoId` inválido, inativo ou de outra instituição |
| 422 | `Este documento já foi validado e não pode ser alterado. Contacte a coordenação.` | Documento já VALIDADO |
| 422 | `O ficheiro está vazio.` / `Só são aceites ficheiros PDF.` | Ficheiro inválido |

### `DELETE /api/estudantes/me/documentos/{tipoId}` — Apagar

**Resposta `204 No Content`.**

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Documento não encontrado.` | Não há documento deste tipo |
| 422 | `Este documento já foi validado e não pode ser alterado. Contacte a coordenação.` | Documento VALIDADO |

### `GET /api/estudantes/me/documentos/{tipoId}/ficheiro` — Descarregar o meu PDF

**Resposta `200 OK`:** o PDF. **Erros:** 404 `Documento não encontrado.` · 404 `O ficheiro não foi encontrado no armazenamento.`

### `GET /api/estudantes/{id}/documentos` — Documentos de um estudante

**Acesso:** ADMIN, INSTITUICAO, ORIENTADOR. Mesmo formato de `GET /api/estudantes/me/documentos`.
**Erro:** 404 `Estudante não encontrado.`

---

## Parte 3 — Validação pela coordenação

> **Regra importante — `ficheiroId`:** validar e rejeitar exigem o `ficheiroId` do ficheiro que a coordenação
> **abriu**. Se o estudante o tiver substituído entretanto, a decisão não se aplica (para não validar um ficheiro
> que ninguém viu). O `ficheiroId` vem em cada item da fila de pendentes.

### `GET /api/documentos/pendentes` — Fila de pendentes

| Parâmetro | Tipo | Obrigatório | Efeito |
|---|---|---|---|
| `tipoId` | número | não | Só deste tipo |
| `page`, `size` | — | não | [Paginação](README.md#6-paginação); 20 por página por omissão. A ordem é sempre **do envio mais antigo para o mais recente**. |

**Resposta `200 OK`:** página de pendentes da instituição.

```json
{
  "content": [
    {
      "id": 5,
      "estudanteId": 7,
      "nomeEstudante": "Ana Estudante",
      "numeroEstudante": "INF2026A01",
      "tipoDocumentoId": 1,
      "tipoNome": "Declaração de frequência",
      "ficheiroId": 12,
      "submetidoEm": "2026-10-27T11:10:00Z"
    }
  ],
  "totalElements": 1,
  "...": "..."
}
```

### `GET /api/documentos/{id}/ficheiro` — Abrir o PDF

**Acesso:** ADMIN, INSTITUICAO, ORIENTADOR. **Resposta `200 OK`:** o PDF atual do documento.
**Erros:** 404 `Documento não encontrado.` (inexistente ou de outra instituição) · 404 `O ficheiro não foi encontrado no armazenamento.`

### `POST /api/documentos/validar` — Validar em lote

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `documentos` | lista | sim | 1 a 100 itens |
| `documentos[].id` | número | sim | ID do documento |
| `documentos[].ficheiroId` | número | sim | ID do ficheiro que foi aberto |

```json
{ "documentos": [ { "id": 5, "ficheiroId": 12 }, { "id": 6, "ficheiroId": 13 } ] }
```

Só os documentos **PENDENTES** são validados; os outros são **ignorados** com o motivo. IDs repetidos contam uma vez.
O pedido nunca falha por causa de um item: devolve sempre o resumo.

**Resposta `200 OK`**

```json
{
  "validados": 1,
  "ignorados": [ { "id": 6, "motivo": "O documento foi substituído entretanto. Abra-o novamente." } ]
}
```

| Motivo em `ignorados` | Quando |
|---|---|
| `Documento não encontrado.` | ID inexistente ou de outra instituição |
| `O documento foi substituído entretanto. Abra-o novamente.` | `ficheiroId` já não é o ficheiro atual |
| `O documento já está validado.` | Já VALIDADO |
| `O documento está rejeitado.` | Está REJEITADO (o estudante tem de reenviar) |

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `Indique pelo menos um documento.` / `Pode validar no máximo 100 documentos de cada vez.` / `O id do documento é obrigatório.` / `O id do ficheiro é obrigatório.` | Validação |
| 409 | `Os dados foram alterados por outro pedido. Atualize e tente novamente.` | O estudante substituiu um documento no mesmo instante |

### `POST /api/documentos/{id}/rejeitar` — Rejeitar (ou reabrir)

Rejeita um documento PENDENTE, ou **reabre** um VALIDADO para que o estudante o possa corrigir.

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `motivo` | texto | sim | 10 a 500 caracteres. O estudante vê-o. |
| `ficheiroId` | número | sim | ID do ficheiro que foi aberto |

```json
{ "motivo": "Documento ilegível, envie outra vez.", "ficheiroId": 12 }
```

**Resposta `200 OK`:** `DocumentoResponse` com `estado: "REJEITADO"` e o `motivoRejeicao`.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `Indique o motivo da rejeição.` / `O motivo deve ter entre 10 e 500 caracteres.` / `O id do ficheiro é obrigatório.` | Validação |
| 404 | `Documento não encontrado.` | ID inexistente ou de outra instituição |
| 409 | `Os dados foram alterados por outro pedido. Atualize e tente novamente.` | Alteração simultânea |
| 422 | `O documento foi substituído entretanto. Abra-o novamente.` | `ficheiroId` desatualizado |

Cada decisão (validar ou rejeitar) regista quem decidiu, quando, e a origem `MANUAL`.

---

## Parte 4 — Declarações emitidas pelo INSUTEC (Fase 3)

Para os tipos com `origem = INSTITUICAO` o estudante **não envia nada**: a coordenação carrega o PDF que a secretaria emitiu e o estudante confere-o e confirma (ou relata o que está errado). Fluxo em [4. Fluxos](../04-fluxos.md#451-declarações-emitidas-pelo-insutec-fase-3).

**Estados**

| Estado | Como se chega |
|---|---|
| `POR_CONFIRMAR` | A coordenação carregou (ou substituiu) o PDF |
| `VALIDADO` | O estudante confirmou (`origemValidacao = ESTUDANTE`) |
| `CONTESTADO` | O estudante relatou uma inconsistência (`mensagemEstudante`) |

- Um obrigatório em `POR_CONFIRMAR` ou `CONTESTADO` **não conta como entregue**: aparece em `documentacao.porConfirmar` e impede a candidatura (`… por confirmar: Declaração com notas.`).
- O estudante não envia, substitui nem apaga estes documentos: **422** `Este documento é emitido pelo INSUTEC e só a coordenação o pode alterar.`
- Substituir (coordenação) volta sempre a `POR_CONFIRMAR` e limpa a validação e a mensagem (que fica no histórico).
- Não passam pela fila de validação, nem se rejeitam: `POST /api/documentos/{id}/rejeitar` dá **422** `As declarações do INSUTEC não se rejeitam: carregue o PDF corrigido.`; na validação em lote aparecem em `ignorados` com `O documento é emitido pelo INSUTEC e é confirmado pelo estudante.`

**Tipos sem validação** (`origem = ESTUDANTE`, `exigeValidacao = false`): o envio fica logo `VALIDADO` (`origemValidacao = DISPENSADA`). O estudante pode substituir ou apagar enquanto não tiver um estágio (que não tenha sido interrompido): **422** `Já tem um estágio; contacte a coordenação para alterar este documento.`

### Estudante

| Verbo | Rota | Para quê |
|---|---|---|
| POST | `/api/estudantes/me/documentos/{tipoId}/confirmar` | `{ "ficheiroId": 12 }` — confirmar e submeter → `VALIDADO` |
| POST | `/api/estudantes/me/documentos/{tipoId}/relatar` | `{ "ficheiroId": 12, "mensagem": "A média está errada." }` (1–1000) → `CONTESTADO` |

`ficheiroId` é o PDF que o estudante abriu (`documento.ficheiro.id`). Se a coordenação o substituiu entretanto: **422** `O documento foi substituído entretanto. Abra-o novamente.`

Fora de `POR_CONFIRMAR` (ou num tipo que não é do INSUTEC): **422** `Este documento não está à espera da sua confirmação.` · mensagem vazia: **400** `Descreva a inconsistência.`

`GET /api/estudantes/me/documentos` passa a devolver em cada tipo `origem` e `exigeValidacao`; o documento traz `origemValidacao` e `mensagemEstudante`.

### Coordenação (ADMIN, INSTITUICAO)

| Verbo | Rota | Para quê |
|---|---|---|
| POST | `/api/estudantes/{id}/documentos/{tipoId}` | Carregar (ou substituir) o PDF de um estudante. Multipart `ficheiro`. **201** `DocumentoResponse` |
| POST | `/api/tipos-documento/{tipoId}/carregamento/simular` | `{ "nomes": ["INF2026A01.pdf", …] }` (até 200): confere a correspondência **sem gravar** |
| POST | `/api/tipos-documento/{tipoId}/carregamento` | Grava até **10** PDFs de cada vez. Multipart `ficheiros` (repetido) |
| GET | `/api/tipos-documento/{tipoId}/em-falta` | Estudantes com conta ativa sem documento deste tipo (paginado, por nº) |
| GET | `/api/documentos/contestados` | Documentos `CONTESTADO`, com a mensagem do estudante (paginado, relato mais antigo primeiro) |
| GET | `/api/documentos/{id}/ocorrencias` | Histórico: `CARREGADO`, `CONFIRMADO`, `CONTESTADO`, `SUBSTITUIDO` (com mensagem e autor) |

**Correspondência ficheiro → estudante:** o nome do ficheiro, sem pasta, sem `.pdf` (qualquer caixa) e sem espaços, tem de ser igual ao `numeroEstudante` de um estudante da instituição (sem distinguir maiúsculas): `" inf2026a01 .PDF"` → `INF2026A01`. Se dois estudantes tiverem números que só diferem nas maiúsculas, o ficheiro vai para `semEstudante` (carrega-se um a um).

**Resposta** da simulação e da gravação:

```json
{
  "associados": [ { "ficheiro": "INF2026A14.pdf", "estudanteId": 11, "nome": "Bruno Lopes", "numero": "INF2026A14", "substitui": true } ],
  "semEstudante": ["X1.pdf"],
  "repetidos": ["INF2026A01.pdf", "INF2026A01 .pdf"],
  "invalidos": [ { "ficheiro": "notas.docx", "motivo": "Só são aceites ficheiros PDF." } ]
}
```

- Na gravação, cada ficheiro grava-se na sua transação: um ficheiro rejeitado (vazio, não-PDF) vai para `invalidos` e os outros gravam-se.
- O frontend simula primeiro todos os nomes e depois envia os associados em grupos de 10 (o pedido aceita até 51 MB; cada ficheiro até 5 MB).

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `Pode carregar no máximo 200 ficheiros de cada vez.` / `Envie no máximo 10 ficheiros de cada vez.` | Demasiados nomes / ficheiros |
| 404 | `Estudante não encontrado.` | Carregar um para estudante de outra instituição |
| 422 | `Só se carregam documentos de tipos emitidos pelo INSUTEC.` | Tipo com origem `ESTUDANTE` |
| 422 | `O tipo de documento não existe ou está inativo.` | |

---

## Como testar (percurso completo)

1. **Coordenação:** criar dois tipos obrigatórios ("Declaração de frequência", "Declaração com notas").
2. **Estudante:** `GET /me/documentos` → 2 itens com `documento: null`; `GET /me/perfil` → `documentacao.podeCandidatar: false`.
3. **Estudante:** enviar um PDF para cada tipo → `podeCandidatar: true`, `documentosValidados: false`.
4. **Estudante:** tentar enviar um PNG renomeado para `.pdf` → 422.
5. **Coordenação:** `GET /documentos/pendentes` → 2 itens; anotar `id` e `ficheiroId`.
6. **Coordenação:** rejeitar um com motivo → o estudante vê `REJEITADO` e o motivo; `podeCandidatar: false`.
7. **Coordenação:** validar o outro → `validados: 1`.
8. **Estudante:** tentar substituir o validado → 422.
9. **Estudante:** reenviar o rejeitado → volta a PENDENTE.
10. **Coordenação:** validar com o `ficheiroId` **antigo** → ignorado ("substituído entretanto"); com o novo → validado.
11. **Estudante:** `GET /me/perfil` → `documentosValidados: true`.

Percurso das declarações do INSUTEC: `bash scripts/e2e-fase3a.sh`.
