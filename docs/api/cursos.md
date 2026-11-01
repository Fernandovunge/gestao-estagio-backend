# Cursos — `/api/cursos`

[← Guia da API](README.md)

Os cursos pertencem à instituição de quem os cria (INSUTEC no caso do ADMIN). São usados para associar o estudante ao seu curso.

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/cursos?todos=` | Qualquer conta autenticada | Listar os cursos **ativos**; com `todos=true`, a coordenação e o ADMIN veem também os inativos (para os reativar) |
| POST | `/api/cursos` | ADMIN, INSTITUICAO | Criar |
| PUT | `/api/cursos/{id}` | ADMIN, INSTITUICAO | Editar |
| PATCH | `/api/cursos/{id}/ativar` | ADMIN, INSTITUICAO | Ativar |
| PATCH | `/api/cursos/{id}/desativar` | ADMIN, INSTITUICAO | Desativar |

### Formato de um curso

```json
{ "id": 1, "nome": "Engenharia Informática", "sigla": "EI", "ativo": true }
```

---

## `GET /api/cursos` — Listar

**Acesso:** qualquer conta autenticada. **Resposta `200 OK`:** lista (não paginada) dos cursos **ativos** da instituição, por nome.

```json
[ { "id": 1, "nome": "Engenharia Informática", "sigla": "EI", "ativo": true } ]
```

Os cursos desativados não aparecem aqui (deixam de poder ser escolhidos para novos estudantes).

---

## `POST /api/cursos` — Criar

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nome` | texto | sim | Máx. 150. Único na instituição (sem distinguir maiúsculas) |
| `sigla` | texto | não | Máx. 20 |

```json
{ "nome": "Engenharia Informática", "sigla": "EI" }
```

**Resposta `201 Created`:** o curso criado (`ativo: true`).

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O nome do curso é obrigatório.` / `O nome do curso não pode exceder 150 caracteres.` / `A sigla não pode exceder 20 caracteres.` | Validação |
| 403 | `Não tem permissão para executar esta operação.` | Papel sem permissão |
| 409 | `Já existe um curso com este nome.` | Nome repetido |

---

## `PUT /api/cursos/{id}` — Editar

Mesmo corpo do POST. Omitir `sigla` (ou enviar `null`) **mantém** a sigla atual; enviar `"sigla": ""` retira-a.

**Resposta `200 OK`:** o curso atualizado.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | (validação, como no POST) | |
| 404 | `Curso não encontrado.` | ID inexistente ou de outra instituição |
| 409 | `Já existe um curso com este nome.` | Nome igual ao de outro curso |

---

## `PATCH /api/cursos/{id}/ativar` e `/desativar`

**Corpo:** nenhum. **Resposta `200 OK`:** o curso com o novo `ativo`.

Desativar não retira o curso aos estudantes que já o têm; só impede que seja escolhido em novos registos ou edições.

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Curso não encontrado.` | ID inexistente ou de outra instituição |

**Como testar:** criar "Engenharia Informática" → criar outra vez com "engenharia informática" → 409 → desativar → `GET /api/cursos` já não o mostra.
