# Orientadores — `/api/orientadores`

[← Guia da API](README.md)

Docentes do INSUTEC que acompanham os estágios pela escola. Todas as rotas exigem **ADMIN** ou **INSTITUICAO**
e só mostram orientadores da instituição de quem pede.

| Verbo | Rota | Para quê |
|---|---|---|
| POST | `/api/orientadores` | Criar (devolve a senha temporária) |
| GET | `/api/orientadores` | Listar e pesquisar (paginado) |
| PATCH | `/api/orientadores/{id}/ativar` | Ativar |
| PATCH | `/api/orientadores/{id}/desativar` | Desativar |

Para repor a senha de um orientador: `POST /api/usuarios/{id}/repor-senha` ([contas.md](contas.md)).

### Formato de um orientador

```json
{ "id": 5, "nomeCompleto": "Prof. João Silva", "email": "joao.silva@insutec.ao", "departamento": "Informática", "contaAtiva": true, "estagiosAtivos": 3 }
```

---

## `POST /api/orientadores` — Criar

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nomeCompleto` | texto | sim | Máx. 150 |
| `email` | texto | sim | Email válido, máx. 254, único |
| `departamento` | texto | não | Máx. 120 |

```json
{ "nomeCompleto": "Prof. João Silva", "email": "joao.silva@insutec.ao", "departamento": "Informática" }
```

**Resposta `201 Created`**

```json
{ "id": 5, "nomeCompleto": "Prof. João Silva", "email": "joao.silva@insutec.ao", "papel": "ORIENTADOR", "senhaTemporaria": "Hk7mPq2xZt9a", "credenciaisEnviadas": false }
```

> **Fase 6:** com o email ligado, a senha vai por email ao dono e a resposta traz `"senhaTemporaria": null` e `"credenciaisEnviadas": true`. Com o email desligado ou em falha, vem como acima, com `"credenciaisEnviadas": false`. Ver [notificacoes.md](notificacoes.md#credenciais-por-email).

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O nome completo é obrigatório.` / `O email é obrigatório.` / `O endereço de email não é válido.` / `O departamento não pode exceder 120 caracteres.` | Validação |
| 403 | `Não tem permissão para executar esta operação.` | Papel sem permissão |
| 409 | `Já existe uma conta associada a este email.` | Email repetido |

---

## `GET /api/orientadores` — Listar e pesquisar

| Parâmetro | Tipo | Efeito |
|---|---|---|
| `termo` | texto, opcional | Procura no nome ou no email (contém, sem distinguir maiúsculas) |
| `page`, `size`, `sort` | opcional | [Paginação](README.md#6-paginação); 10 por página por omissão |

**Resposta `200 OK`:** página de orientadores. Cada um traz `estagiosAtivos`: quantos estágios em preparação ou em curso acompanha (uma só contagem para a página).

---

## `PATCH /api/orientadores/{id}/ativar` e `/desativar`

**Corpo:** nenhum. **Resposta `200 OK`:** o orientador atualizado. Desativar bloqueia o login e os pedidos seguintes.

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Orientador não encontrado.` | ID inexistente ou de outra instituição |

**Como testar:** criar → login do orientador com a senha temporária → `alterar-senha` → `GET /api/estudantes/{id}/perfil` de um estudante → 200.

## `PUT /api/orientadores/{id}` — Editar (2026-11-21)

A coordenação corrige um orientador da sua instituição: `nomeCompleto` (obrigatório), `telefone` (Telefone: 9 dígitos começados por 9 ou 2, `+244` opcional; guarda-se `+244 XXX XXX XXX`. Vazio = `null`.), `areaEspecialidade` (máx. 150). A resposta (e a lista) traz `telefone`, `areaEspecialidade` e `emailPendente`. Outra instituição → 404 `Orientador não encontrado.`
