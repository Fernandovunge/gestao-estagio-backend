# Utilizador autenticado — `/api/me`

[← Guia da API](README.md)

## `GET /api/me` — Quem sou eu

**Acesso:** qualquer conta autenticada (com a senha já trocada).

Devolve os dados da conta e o perfil próprio do papel. É a rota que o frontend chama logo a seguir ao login
para saber que menus mostrar.

**Parâmetros:** nenhum. A conta é a do token.

**Resposta `200 OK`**

| Campo | Tipo | Preenchido para |
|---|---|---|
| `id` | número | todos |
| `nomeCompleto` | texto | todos |
| `email` | texto | todos |
| `papeis` | lista de texto | todos |
| `instituicao` | `{id, nome, sigla}` | coordenação, orientadores, estudantes (`null` para ADMIN inicial, empresas e supervisores) |
| `estudante` | perfil completo (ver [perfil-estudante.md](perfil-estudante.md#get-apiestudantesmeperfil--ver-o-meu-perfil)) | ESTUDANTE |
| `orientador` | `{id, nomeCompleto, email, departamento, contaAtiva}` | ORIENTADOR |
| `supervisor` | `{id, nomeCompleto, email, cargo, telefone, contaAtiva, empresaId, nomeEmpresa}` | SUPERVISOR |
| `empresa` | `{id, nome, estadoAprovacao}` | EMPRESA (a sua) e SUPERVISOR (a empresa onde trabalha) |

Os campos que não se aplicam ao papel vêm a `null`.

Exemplo para um supervisor:

```json
{
  "id": 12,
  "nomeCompleto": "Carlos Supervisor",
  "email": "sup@techangola.ao",
  "papeis": ["SUPERVISOR"],
  "instituicao": null,
  "estudante": null,
  "orientador": null,
  "supervisor": {
    "id": 12,
    "nomeCompleto": "Carlos Supervisor",
    "email": "sup@techangola.ao",
    "cargo": "Engenheiro de Software",
    "telefone": "923000000",
    "contaAtiva": true,
    "empresaId": 1,
    "nomeEmpresa": "Tech Angola"
  },
  "empresa": { "id": 1, "nome": "Tech Angola", "estadoAprovacao": "APROVADA" }
}
```

**Erros**

| Código | Mensagem | Quando |
|---|---|---|
| 401 | (sem corpo) | Sem token, token inválido ou expirado |
| 403 | (sem corpo) | Senha por trocar, ou conta desativada |

**Como testar:** fazer `GET {{base}}/me` com o token de cada papel e confirmar que só o bloco desse papel vem preenchido.

## `GET` / `PUT /api/conta/meus-dados` — A minha conta (2026-11-21)

Cada conta mantém os seus dados não críticos. `PUT` aceita só `telefone`, `formacao` (só SUPERVISOR) e `emergenciaNome`, `emergenciaParentesco`, `emergenciaTelefone` (só ESTUDANTE); um campo de outro papel com valor → 422 `Este campo não se aplica à sua conta.`; nome, email, BI, turma, departamento ou área → 400 (campo que não existe neste pedido).

Resposta: `nomeCompleto`, `email`, `emailPendente`, `telefone`, `papel`, `formacao`, `departamento`, `cargo`, `areaEspecialidade`, `emergenciaNome`, `emergenciaParentesco`, `emergenciaTelefone`, `turma`, `turno` (os que não se aplicam vêm `null`).
