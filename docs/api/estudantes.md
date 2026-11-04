# Estudantes (gestão pela coordenação) — `/api/estudantes`

[← Guia da API](README.md)

Rotas usadas pela coordenação (e pelo ADMIN) para registar e gerir estudantes, e pelos orientadores para consultar.
As rotas do **próprio estudante** (`/api/estudantes/me/...`) estão em [perfil-estudante.md](perfil-estudante.md) e [documentos.md](documentos.md).

> O **ID do estudante** é o ID da sua conta de utilizador.

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| POST | `/api/estudantes` | ADMIN, INSTITUICAO | Registar (devolve a senha temporária) |
| PUT | `/api/estudantes/{id}` | ADMIN, INSTITUICAO | Editar nome, email, curso e ano |
| GET | `/api/estudantes` | ADMIN, INSTITUICAO | Listar (paginado) |
| GET | `/api/estudantes/pesquisar?termo=` | ADMIN, INSTITUICAO | Pesquisar por nº ou nome (paginado) |
| GET | `/api/estudantes/{id}` | ADMIN, INSTITUICAO | Dados básicos |
| PATCH | `/api/estudantes/{id}/ativar` | ADMIN, INSTITUICAO | Ativar a conta |
| PATCH | `/api/estudantes/{id}/desativar` | ADMIN, INSTITUICAO | Desativar a conta |
| GET | `/api/estudantes/{id}/perfil` | ADMIN, INSTITUICAO, ORIENTADOR | Perfil completo |
| GET | `/api/estudantes/{id}/cv` | ADMIN, INSTITUICAO, ORIENTADOR | Descarregar o CV (PDF) |
| GET | `/api/estudantes/{id}/documentos` | ADMIN, INSTITUICAO, ORIENTADOR | Situação de cada documento |

Para repor a senha de um estudante: `POST /api/usuarios/{id}/repor-senha` ([contas.md](contas.md)).

### Formato básico de um estudante (`EstudanteResponse`)

```json
{
  "id": 7,
  "nomeCompleto": "Ana Estudante",
  "email": "ana@insutec.ao",
  "numeroEstudante": "INF2026A01",
  "contaAtiva": true,
  "cursoId": 1,
  "cursoNome": "Engenharia Informática",
  "anoCurricular": 3
}
```

---

## `POST /api/estudantes` — Registar

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nomeCompleto` | texto | sim | Máx. 150 |
| `email` | texto | sim | Email válido, máx. 254, único (guardado em minúsculas) |
| `numeroEstudante` | texto | sim | Máx. 30, único. Serve também para fazer login. |
| `cursoId` | número | não | Curso **ativo** da mesma instituição |
| `anoCurricular` | número | não | 1 a 6 |

```json
{
  "nomeCompleto": "Ana Estudante",
  "email": "ana@insutec.ao",
  "numeroEstudante": "INF2026A01",
  "cursoId": 1,
  "anoCurricular": 3
}
```

**Resposta `201 Created`** — o estudante e a **senha temporária** (mostrada só aqui):

```json
{
  "id": 7,
  "nomeCompleto": "Ana Estudante",
  "email": "ana@insutec.ao",
  "numeroEstudante": "INF2026A01",
  "contaAtiva": true,
  "cursoId": 1,
  "cursoNome": "Engenharia Informática",
  "anoCurricular": 3,
  "senhaTemporaria": "k7Pq2xRmZt9a",
  "credenciaisEnviadas": false
}
```

> **Fase 6:** com o email ligado, a senha vai por email ao dono e a resposta traz `"senhaTemporaria": null` e `"credenciaisEnviadas": true`. Com o email desligado ou em falha, vem como acima, com `"credenciaisEnviadas": false`. Ver [notificacoes.md](notificacoes.md#credenciais-por-email).

O estudante entra com o `numeroEstudante` (ou o email) e a `senhaTemporaria`, e tem de trocar a senha no primeiro acesso.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O nome completo é obrigatório.` / `O email é obrigatório.` / `O endereço de email não é válido.` / `O número de estudante é obrigatório.` / `O ano curricular deve estar entre 1 e 6.` | Validação |
| 403 | `Não tem permissão para executar esta operação.` | Papel sem permissão |
| 409 | `Já existe um estudante com este número.` | Nº repetido |
| 409 | `Já existe uma conta associada a este email.` | Email repetido |
| 422 | `O curso indicado não existe ou está inativo.` | `cursoId` inválido, inativo ou de outra instituição |

---

## `PUT /api/estudantes/{id}` — Editar

Dados geridos pela coordenação. **Não** altera o nº de estudante, a senha, o papel nem o estado da conta.

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nomeCompleto` | texto | sim | Máx. 150 |
| `email` | texto | sim | Email válido, máx. 254, único |
| `cursoId` | número | não | Curso ativo da instituição do estudante. Omitir **mantém** o curso atual. |
| `anoCurricular` | número | não | 1 a 6. Omitir **mantém** o ano atual. |

```json
{ "nomeCompleto": "Ana Maria Estudante", "email": "ana@insutec.ao", "cursoId": 1, "anoCurricular": 4 }
```

**Resposta `200 OK`:** `EstudanteResponse`.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O nome completo é obrigatório` / `O e-mail é obrigatório.` / `O e-mail informado não é válido.` / `O ano curricular deve estar entre 1 e 6.` | Validação |
| 404 | `Estudante não encontrado.` | ID inexistente |
| 409 | `Já existe uma conta associada a este e-mail.` | Email de outra conta |
| 422 | `O curso indicado não existe ou está inativo.` | Curso inválido |

---

## `GET /api/estudantes` — Listar

| Parâmetro | Efeito |
|---|---|
| `page`, `size`, `sort` | [Paginação](README.md#6-paginação); 10 por página, ordenados por `numeroEstudante` por omissão |

**Resposta `200 OK`:** página de `EstudanteResponse`.

## `GET /api/estudantes/pesquisar` — Pesquisar

| Parâmetro | Tipo | Obrigatório | Efeito |
|---|---|---|---|
| `termo` | texto | **sim** (pode ser vazio) | Procura no nº de estudante ou no nome (contém, sem distinguir maiúsculas). Vazio = todos. |
| `page`, `size`, `sort` | — | não | Como em Listar |

Exemplo: `GET /api/estudantes/pesquisar?termo=ana`

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O pedido contém dados em falta ou num formato inválido.` | Falta o parâmetro `termo` |

## `GET /api/estudantes/{id}` — Dados básicos

**Resposta `200 OK`:** `EstudanteResponse`. **Erro:** 404 `Estudante não encontrado.`

## `PATCH /api/estudantes/{id}/ativar` e `/desativar`

**Corpo:** nenhum. **Resposta `200 OK`:** `EstudanteResponse` com o novo `contaAtiva`.
Desativar bloqueia o estudante a partir do pedido seguinte. **Erro:** 404 `Estudante não encontrado.`

---

## `GET /api/estudantes/{id}/perfil` — Perfil completo

**Acesso:** ADMIN, INSTITUICAO, ORIENTADOR.
**Resposta `200 OK`:** o mesmo formato de `GET /api/estudantes/me/perfil` (ver [perfil-estudante.md](perfil-estudante.md#get-apiestudantesmeperfil--ver-o-meu-perfil)), com completude e situação documental.
**Erro:** 404 `Estudante não encontrado.`

## `GET /api/estudantes/{id}/cv` — Descarregar o CV

**Acesso:** ADMIN, INSTITUICAO, ORIENTADOR.

**Resposta `200 OK`:** o ficheiro PDF, com os cabeçalhos
`Content-Type: application/pdf` e `Content-Disposition: inline; filename="<nome original>"` (o browser abre-o diretamente).

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Estudante não encontrado.` | ID inexistente |
| 404 | `O estudante ainda não enviou o CV.` | Sem CV |
| 404 | `O ficheiro não foi encontrado no armazenamento.` | O registo existe mas o ficheiro desapareceu do disco |

## `GET /api/estudantes/{id}/documentos` — Situação dos documentos

**Acesso:** ADMIN, INSTITUICAO, ORIENTADOR.
**Resposta `200 OK`:** igual a `GET /api/estudantes/me/documentos` (ver [documentos.md](documentos.md#get-apiestudantesmedocumentos--os-meus-documentos)).
**Erro:** 404 `Estudante não encontrado.`

**Como testar (percurso):** criar estudante → guardar `senhaTemporaria` → login com o nº de estudante → `alterar-senha` → como coordenação, `GET /api/estudantes/pesquisar?termo=INF2026` → `PATCH .../desativar` → o estudante recebe 403 no pedido seguinte.
