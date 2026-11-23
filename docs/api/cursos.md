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
| GET | `/api/cursos/{id}/plano` | ADMIN, INSTITUICAO | Ler o plano do curso (404 `O curso ainda não tem plano.`) |
| PUT | `/api/cursos/{id}/plano` | ADMIN, INSTITUICAO | Gravar o plano do curso inteiro (substitui o anterior) |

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

---

## Plano do curso — `GET` / `PUT /api/cursos/{id}/plano` (2026-11-23)

**Acesso:** ADMIN e coordenação, só cursos da sua instituição (404 `Curso não encontrado.` nos outros). O plano do curso é o que se copia para cada **estágio interno** (ver [estagios.md](estagios.md#estágio-interno-2026-11-23)); mudá-lo não mexe nos estágios já criados.

**Pedido (`PUT`):**

```json
{ "modulos": [
  { "nome": "Introdução e ambientação", "objetivo": "Conhecer a instituição.", "horas": 4,
    "atividades": [ { "titulo": "Conhecer a equipa e as regras", "descricao": null } ] },
  { "nome": "Suporte técnico e infraestrutura", "horas": 16, "atividades": [] } ] }
```

| Regra | Erro |
|---|---|
| Pelo menos um módulo | 422 `O plano tem de ter pelo menos um módulo.` |
| Nome do módulo (até 120), objetivo até 500 | 400 `Indique o nome do módulo.` / `O objetivo do módulo tem no máximo 500 caracteres.` |
| Horas ≥ 0,5, de meia em meia hora | 400 `As horas do módulo têm de ser pelo menos 0,5.` / `As horas do módulo vão de meia em meia hora.` |
| Título da atividade (até 200) | 400 `Indique o título da atividade.` |

Um módulo pode não ter atividades: ao criar o estágio, ganha uma com o nome do módulo. O total não tem de dar 80 h (o aviso é do frontend).

**Resposta `200 OK`:** `{ "cursoId", "totalHoras", "modulos": [ { "id", "nome", "objetivo", "horas", "atividades": [ { "id", "titulo", "descricao" } ] } ] }`.

