# Supervisores — `/api/empresas/me/supervisores`

[← Guia da API](README.md)

Funcionários da empresa que vão acompanhar o estagiário no local (as funções de acompanhamento chegam na Fase 4).
Todas as rotas exigem o papel **EMPRESA** e só mostram os supervisores **da própria empresa**.
Um supervisor de outra empresa dá **404** (para não revelar que existe).

| Verbo | Rota | Para quê |
|---|---|---|
| POST | `/api/empresas/me/supervisores` | Criar (devolve a senha temporária) |
| GET | `/api/empresas/me/supervisores` | Listar (paginado) |
| PATCH | `/api/empresas/me/supervisores/{id}/ativar` | Ativar |
| PATCH | `/api/empresas/me/supervisores/{id}/desativar` | Desativar |
| POST | `/api/empresas/me/supervisores/{id}/repor-senha` | Nova senha temporária |

### Formato de um supervisor

```json
{
  "id": 12,
  "nomeCompleto": "Carlos Supervisor",
  "email": "sup@techangola.ao",
  "cargo": "Engenheiro de Software",
  "telefone": "923000000",
  "contaAtiva": true,
  "empresaId": 1,
  "nomeEmpresa": "Tech Angola"
}
```

---

## `POST /api/empresas/me/supervisores` — Criar

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nomeCompleto` | texto | sim | Máx. 150 |
| `email` | texto | sim | Email válido, máx. 254, único |
| `cargo` | texto | não | Máx. 120 |
| `telefone` | texto | não | Máx. 30 |

```json
{ "nomeCompleto": "Carlos Supervisor", "email": "sup@techangola.ao", "cargo": "Engenheiro de Software", "telefone": "923000000" }
```

**Resposta `201 Created`**

```json
{ "id": 12, "nomeCompleto": "Carlos Supervisor", "email": "sup@techangola.ao", "papel": "SUPERVISOR", "senhaTemporaria": "Pq7mHk2xZt9a", "credenciaisEnviadas": false }
```

> **Fase 6:** com o email ligado, a senha vai por email ao dono e a resposta traz `"senhaTemporaria": null` e `"credenciaisEnviadas": true`. Com o email desligado ou em falha, vem como acima, com `"credenciaisEnviadas": false`. Ver [notificacoes.md](notificacoes.md#credenciais-por-email).

O supervisor entra com o email e a senha temporária, e tem de a trocar no primeiro acesso.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O nome completo é obrigatório.` / `O email é obrigatório.` / `O endereço de email não é válido.` / `O cargo não pode exceder 120 caracteres.` / `O telefone não pode exceder 30 caracteres.` | Validação |
| 403 | `Não tem permissão para executar esta operação.` | Não é EMPRESA |
| 403 | `O utilizador autenticado não está associado a uma empresa.` | Conta EMPRESA sem empresa ligada |
| 409 | `Já existe uma conta associada a este email.` | Email repetido |

## `GET /api/empresas/me/supervisores` — Listar

[Paginação](README.md#6-paginação): 10 por página por omissão. **Resposta `200 OK`:** página de supervisores.

## `PATCH /api/empresas/me/supervisores/{id}/ativar` e `/desativar`

**Corpo:** nenhum. **Resposta `200 OK`:** o supervisor atualizado. Desativar bloqueia-o a partir do pedido seguinte.

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Supervisor não encontrado.` | ID inexistente ou de outra empresa |

## `POST /api/empresas/me/supervisores/{id}/repor-senha` — Nova senha

**Corpo:** nenhum. **Resposta `200 OK`**

```json
{ "usuarioId": 12, "senhaTemporaria": "Zt9aPq7mHk2x", "credenciaisEnviadas": false }
```

> **Fase 6:** com o email ligado, a senha vai por email ao dono e a resposta traz `"senhaTemporaria": null` e `"credenciaisEnviadas": true`. Com o email desligado ou em falha, vem como acima, com `"credenciaisEnviadas": false`. Ver [notificacoes.md](notificacoes.md#credenciais-por-email).

A conta volta a ter troca de senha obrigatória. **Erro:** 404 `Supervisor não encontrado.`

**Como testar:** como empresa, criar supervisor → login do supervisor → `alterar-senha` → `GET /api/me` mostra `supervisor` e `empresa` →
o supervisor tenta `GET /api/empresas/me/supervisores` → 403 → a empresa desativa-o → `GET /api/me` do supervisor → 403.

## `PUT /api/empresas/me/supervisores/{id}` — Editar (2026-11-21)

A empresa corrige os dados de um supervisor seu. O email muda pelo pedido confirmado por link ([contas.md](contas.md)).

| Campo | Regras |
|---|---|
| `nomeCompleto` | Obrigatório, máx. 150 |
| `cargo` | Máx. 120 |
| `telefone` | Telefone: 9 dígitos começados por 9 ou 2, `+244` opcional; guarda-se `+244 XXX XXX XXX`. Vazio = `null`. (também ao criar) |
| `departamento` | Máx. 100 |
| `formacao` | Máx. 150 (o próprio supervisor também a edita em "os meus dados") |

Resposta: o supervisor, agora com `departamento`, `formacao` e `emailPendente`. O telefone passou da tabela `supervisor` para a conta (`usuario.telefone`, V24). Outra empresa → 404 `Supervisor não encontrado.`
