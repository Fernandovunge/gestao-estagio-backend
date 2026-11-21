# Empresas — `/api/empresas`

[← Guia da API](README.md)

Fluxo completo: **registo (público) → aprovação pelo ADMIN → link de convite → ativação (público) → login**.
Diagrama em [4. Fluxos](../04-fluxos.md#43-empresa-do-registo-ao-primeiro-login).

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| POST | `/api/empresas` | **Público** | Registar uma empresa |
| POST | `/api/empresas/ativar-conta` | **Público** | Definir a senha com o token do convite |
| GET | `/api/empresas` | ADMIN, INSTITUICAO | Listar (paginado) |
| GET | `/api/empresas/pesquisar?termo=` | ADMIN, INSTITUICAO | Pesquisar por nome ou NIF |
| GET | `/api/empresas/estado/{estado}` | ADMIN, INSTITUICAO | Listar por estado |
| GET | `/api/empresas/{id}` | ADMIN, INSTITUICAO | Ver uma empresa |
| PUT | `/api/empresas/{id}` | ADMIN, INSTITUICAO | Editar |
| POST | `/api/empresas/{id}/aprovar` | ADMIN | Aprovar e gerar o convite |
| POST | `/api/empresas/{id}/reenviar-convite` | ADMIN | Gerar um novo link |
| PATCH | `/api/empresas/{id}/rejeitar` | ADMIN | Rejeitar |
| PATCH | `/api/empresas/{id}/ativar` | ADMIN, INSTITUICAO | Ativar (empresa aprovada) |
| PATCH | `/api/empresas/{id}/desativar` | ADMIN, INSTITUICAO | Desativar |

### Formato de uma empresa (`EmpresaResponse`)

```json
{
  "id": 1,
  "nome": "Tech Angola",
  "nif": "5417000001",
  "emailContacto": "rh@techangola.ao",
  "telefone": "923000000",
  "endereco": "Talatona, Luanda",
  "setorAtividade": "Tecnologias de Informação",
  "descricao": "Desenvolvimento de software.",
  "estadoAprovacao": "APROVADA",
  "contaAtiva": true,
  "emailResponsavel": "rh@techangola.ao",
  "nomeAprovador": "Administrador",
  "aprovadaEm": "2026-10-27T12:30:00Z",
  "criadoEm": "2026-10-27T12:00:00Z",
  "atualizadoEm": "2026-10-27T12:30:00Z",
  "contaPorAtivar": false,
  "conviteExpiraEm": null
}
```

| Campo | Significado |
|---|---|
| `estadoAprovacao` | `PENDENTE`, `APROVADA` ou `REJEITADA` |
| `contaAtiva` | Estado administrativo da empresa (não é o mesmo que a conta de login do responsável) |
| `emailResponsavel` | Email da conta de login (`null` até à aprovação) |
| `contaPorAtivar` | Aprovada, mas o responsável ainda não definiu a senha pelo convite |
| `conviteExpiraEm` | Validade do convite pendente, ou `null` |

---

## `POST /api/empresas` — Registar (público)

**Acesso:** público, sem token.

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nome` | texto | sim | Máx. 150 |
| `nif` | texto | sim | Máx. 30. Espaços são removidos e letras passam a maiúsculas. Formato: **10 dígitos** (empresa) ou **BI** (9 dígitos + 2 letras + 3 dígitos, ex.: `123456789LA012`, para empresário em nome individual). Único. |
| `emailContacto` | texto | sim | Email válido, máx. 254, único. Será o login da empresa. |
| `telefone` | texto | não | Máx. 30 |
| `endereco` | texto | não | Máx. 255 |
| `setorAtividade` | texto | não | Máx. 100 |
| `descricao` | texto | não | Máx. 5000 |

```json
{
  "nome": "Tech Angola",
  "nif": "5417000001",
  "emailContacto": "rh@techangola.ao",
  "telefone": "923000000",
  "endereco": "Talatona, Luanda",
  "setorAtividade": "Tecnologias de Informação",
  "descricao": "Desenvolvimento de software."
}
```

**Resposta `201 Created`:** `EmpresaResponse` com `estadoAprovacao: "PENDENTE"` e `contaAtiva: false`. Ainda não há conta de login.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O nome da empresa é obrigatório.`, `O NIF é obrigatório.`, `O email de contacto é obrigatório.`, `O email de contacto não é válido.`, `O <campo> não pode exceder N caracteres.` | Validação (a mensagem indica sempre o campo) |
| 409 | `Já existe uma empresa com este NIF.` | NIF repetido |
| 409 | `Já existe uma empresa com este email.` | Email repetido (não distingue maiúsculas) |
| 409 | `Já existe uma empresa com estes dados.` | Conflito detetado pela base de dados |
| 422 | `NIF inválido. Utilize 10 dígitos para uma empresa ou o formato de BI aplicável ao empresário em nome individual.` | Formato do NIF |

---

## `POST /api/empresas/{id}/aprovar` — Aprovar

**Acesso:** ADMIN. **Corpo:** nenhum.

O que acontece: cria a conta de login da empresa (papel EMPRESA, **inativa** e com uma senha aleatória que ninguém conhece),
marca a empresa como APROVADA e ativa, e gera um **convite válido 48 horas**.

**Resposta `200 OK`**

```json
{
  "empresaId": 1,
  "nomeEmpresa": "Tech Angola",
  "emailDestino": "rh@techangola.ao",
  "linkAtivacao": "http://localhost:4200/ativar-conta?token=Q2x4b3l...",
  "expiraEm": "2026-10-29T12:30:00Z",
  "credenciaisEnviadas": false
}
```

O link aponta para o frontend (`FRONTEND_URL`). Para testar só a API, copiar o valor depois de `token=`.
**Fase 6:** com o email ligado, o link vai por email para o `emailDestino` e a resposta traz `"linkAtivacao": null` e `"credenciaisEnviadas": true`. Com o email desligado ou em falha, o link vem na resposta (como acima) e o ADMIN entrega-o à empresa. O mesmo vale para `reenviar-convite`.

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Empresa não encontrada.` | ID inexistente |
| 409 | `O email de contacto já está associado a outra conta.` | Já existe um utilizador com esse email |
| 422 | `Esta empresa já foi aprovada. Utilize a operação de reenvio do convite.` | Já aprovada |
| 422 | `Apenas empresas pendentes podem ser aprovadas.` | Empresa rejeitada |

## `POST /api/empresas/{id}/reenviar-convite` — Novo link

**Acesso:** ADMIN. **Corpo:** nenhum. **Resposta `200 OK`:** igual à aprovação, com um token novo. O anterior deixa de valer.

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Empresa não encontrada.` | |
| 422 | `Só é possível reenviar o convite a empresas aprovadas.` | Não aprovada |
| 422 | `A empresa está desativada. Ative-a antes de reenviar o convite.` | Empresa desativada |
| 422 | `A conta desta empresa já foi ativada.` | A empresa já definiu a senha |

## `POST /api/empresas/ativar-conta` — Ativar a conta (público)

**Acesso:** público, sem token.

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `token` | texto | sim | O valor depois de `token=` no link |
| `definirSenha` | texto | sim | [Senha forte](autenticacao.md#senha-forte-2026-11-20): 8 a 72 caracteres, maiúscula, minúscula, algarismo e símbolo, sem sequências nem o nome ou o email |

```json
{ "token": "Q2x4b3l...", "definirSenha": "SenhaDaEmpresa#2026" }
```

**Resposta `204 No Content`.** A conta fica ativa, **sem** troca de senha obrigatória, e o convite é apagado (não serve duas vezes).
A seguir: `POST /api/auth/login` com `emailContacto` e a senha definida.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O tken é obrigatorio` / `Informe a senha que deseja usar` / `A senha deve conter entre 8 a 72 caracteres` | Validação |
| 422 | `Token de ativação inválido ou já utilizado.` | Token errado, já usado ou substituído |
| 422 | `O link de ativação expirou. Solicite um novo convite.` | Mais de 48 h |
| 422 | `A empresa não está aprovada.` / `A conta empresarial encontra-se desativada.` | Estado da empresa mudou |
| 422 | `Esta conta já foi ativada. Inicie sessão.` | Já ativada |

---

## `GET /api/empresas` — Listar

**Acesso:** ADMIN, INSTITUICAO. [Paginação](README.md#6-paginação): 10 por página, ordenadas por `nome`. **Resposta `200 OK`:** página de `EmpresaResponse`.

## `GET /api/empresas/pesquisar` — Pesquisar

| Parâmetro | Obrigatório | Efeito |
|---|---|---|
| `termo` | **sim** (pode ser vazio) | Nome ou NIF (contém, sem distinguir maiúsculas). Vazio = todas. |

Falta o `termo` → 400.

## `GET /api/empresas/estado/{estado}` — Listar por estado

`{estado}`: `PENDENTE`, `APROVADA` ou `REJEITADA` (em maiúsculas). Outro valor → 400. Exemplo: `GET /api/empresas/estado/PENDENTE`.

## `GET /api/empresas/{id}` — Ver

**Resposta `200 OK`:** `EmpresaResponse`. **Erro:** 404 `Empresa não encontrada.`

## `PUT /api/empresas/{id}` — Editar

**Acesso:** ADMIN, INSTITUICAO. O NIF **não** se altera.

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nome` | texto | sim | Máx. 150 |
| `emailContacto` | texto | sim | Email válido, máx. 254 |
| `telefone`, `endereco`, `setorAtividade`, `descricao` | texto | não | Como no registo. **Omitir apaga o valor.** |

Se o email mudar, o email de login da conta responsável muda também. Se a empresa ainda não tinha ativado a conta,
o convite antigo é apagado e o ADMIN tem de usar `reenviar-convite`.

**Resposta `200 OK`:** `EmpresaResponse`.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | (mensagens genéricas, como no registo) | Validação |
| 404 | `Empresa não encontrada.` | |
| 409 | `Já existe uma conta com este email.` | O novo email pertence a outra conta |

## `PATCH /api/empresas/{id}/rejeitar` — Rejeitar

**Acesso:** ADMIN. Marca REJEITADA, desativa a conta responsável (se existir) e apaga convites. **Resposta `200 OK`.**

| Código | Mensagem | Quando |
|---|---|---|
| 422 | `A empresa já foi aprovada. Utilize o procedimento administrativo adequado.` | Já aprovada (usar desativar) |

## `PATCH /api/empresas/{id}/ativar` e `/desativar`

**Acesso:** ADMIN, INSTITUICAO. **Resposta `200 OK`.**

- **Desativar:** a empresa e a conta do responsável ficam inativas; convites pendentes são apagados; as vagas deixam de aparecer aos estudantes.
- **Ativar:** só para empresas **aprovadas**. Reativa a empresa e também a conta do responsável, **se ele já tinha definido a senha** (a empresa volta a entrar com a mesma senha). Se a empresa ainda não tinha ativado a conta pelo convite, a conta continua inativa: o ADMIN usa `POST /api/empresas/{id}/reenviar-convite`, porque os convites são apagados ao desativar.

| Código | Mensagem | Quando |
|---|---|---|
| 422 | `Só é possível ativar uma empresa aprovada.` | Ativar uma pendente/rejeitada |

---

## Como testar (percurso)

1. Sem token: `POST /api/empresas` com o exemplo → 201, `PENDENTE`.
2. Repetir com o mesmo NIF → 409; com o mesmo email (mesmo em maiúsculas) → 409; com `"nif":"123"` → 422; com `"nome":" "` → 400 `O nome da empresa é obrigatório.`
3. ADMIN: `GET /api/empresas/estado/PENDENTE` → aparece.
4. ADMIN: `POST /api/empresas/1/aprovar` → copiar o token do `linkAtivacao`.
5. Login com `rh@techangola.ao` antes de ativar → 401.
6. Sem token: `POST /api/empresas/ativar-conta` → 204. Repetir → 422 (token já usado).
7. Login com o email de contacto e a senha definida → 200, `papeis: ["EMPRESA"]`.

## Atributos novos e a ficha da própria empresa (2026-11-21)

- `PUT /api/empresas/{id}` (coordenação/ADMIN) aceita também `localidade`, `representanteNome` (3–150, com uma letra), `representanteCargo` (máx. 100) e `website` (`http://` ou `https://`, máx. 255). O `telefone` passa a seguir a regra de Angola.
- **Email:** se o email de contacto for também o de entrada de uma conta **que já foi ativada** (mesmo que a empresa esteja agora desativada), mudá-lo aqui dá 422 `O email de uma empresa com conta muda pelo pedido de alteração de email.` (usar `POST /api/usuarios/{responsavel}/email`; ao confirmar, o `emailContacto` acompanha). Empresas por aprovar, à espera de ativação ou externas mudam-no diretamente, como antes.
- `GET` / `PUT /api/empresas/me` (EMPRESA): a ficha da própria empresa — `telefone`, `endereco`, `localidade`, `website`, `representanteNome`, `representanteCargo`, `setorAtividade`, `descricao`. Nome, NIF e email não existem neste pedido (400).
- `EmpresaResponse` traz `localidade`, `representanteNome`, `representanteCargo`, `website` e `emailPendente` (do responsável).
