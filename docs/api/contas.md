# Gestão de contas — `/api/usuarios`

[← Guia da API](README.md)

Vista central de **todas** as contas, para o ADMIN. A **criação** de contas faz-se nas rotas de cada tipo
(estudantes, orientadores, supervisores…), porque cada uma precisa de dados diferentes. A exceção é a conta
da coordenação, criada aqui.

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/usuarios` | ADMIN | Listar e filtrar contas (paginado) |
| GET | `/api/usuarios/{id}` | ADMIN | Ver uma conta |
| PATCH | `/api/usuarios/{id}/ativar` | ADMIN | Ativar uma conta |
| PATCH | `/api/usuarios/{id}/desativar` | ADMIN | Desativar uma conta |
| POST | `/api/usuarios/instituicao` | ADMIN | Criar uma conta da coordenação (papel INSTITUICAO) |
| POST | `/api/usuarios/admin` | ADMIN | Criar outro administrador |
| POST | `/api/usuarios/{id}/repor-senha` | ADMIN, INSTITUICAO | Gerar uma nova senha temporária (alvo ADMIN: enviar um link de redefinição) |

### Formato de uma conta (`ContaResumo`)

```json
{
  "id": 7,
  "nomeCompleto": "Ana Estudante",
  "email": "ana@insutec.ao",
  "papeis": ["ESTUDANTE"],
  "contaAtiva": true,
  "alteracaoSenhaObrigatoria": false,
  "criadoEm": "2026-10-27T10:15:00Z",
  "bloqueadaAte": "2026-11-04T09:19:00Z",
  "ultimoAcesso": "2026-11-04T07:55:00Z"
}
```

Nunca inclui a senha nem o hash.

- `bloqueadaAte`: fim do bloqueio por falhas de login em curso (procurado pelo email e pelo nº de estudante), ou `null`.
- `ultimoAcesso`: último login certo, ou `null`.

---

## `GET /api/usuarios` — Listar contas

**Acesso:** ADMIN.

**Parâmetros (query, todos opcionais)**

| Parâmetro | Tipo | Exemplo | Efeito |
|---|---|---|---|
| `papel` | texto | `ESTUDANTE` | Só contas com este papel. Não distingue maiúsculas. Valores: `ADMIN`, `INSTITUICAO`, `ORIENTADOR`, `ESTUDANTE`, `EMPRESA`, `SUPERVISOR` |
| `termo` | texto | `ana` | Procura no nome **ou** no email (contém, sem distinguir maiúsculas) |
| `ativa` | booleano | `false` | `true` = só ativas · `false` = só desativadas |
| `page`, `size`, `sort` | — | `size=50` | [Paginação](README.md#6-paginação); 20 por página por omissão |

Exemplo: `GET /api/usuarios?papel=SUPERVISOR&ativa=false`

**Resposta `200 OK`:** página de `ContaResumo`.

**Erros:** 403 `Não tem permissão para executar esta operação.` (quem não é ADMIN).

---

## `GET /api/usuarios/{id}` — Ver uma conta

**Acesso:** ADMIN. **Resposta `200 OK`:** um `ContaResumo`.

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Utilizador não encontrado.` | ID inexistente |

---

## `PATCH /api/usuarios/{id}/ativar` e `/desativar`

**Acesso:** ADMIN. **Corpo:** nenhum. **Resposta `200 OK`:** o `ContaResumo` atualizado.

A conta desativada fica bloqueada **no pedido seguinte**, mesmo que tenha um token válido. Ativar não altera a senha.

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Utilizador não encontrado.` | ID inexistente |
| 422 | `Não pode desativar a sua própria conta.` | O ADMIN tenta desativar-se |
| 422 | `Não é possível desativar o último administrador ativo.` | Só resta um ADMIN ativo |
| 422 | `Esta conta é de uma empresa por aprovar ou desativada. Trate da empresa em Empresas.` | Ativar a conta de uma empresa que não está aprovada e ativa (desde 2026-12-04 a conta nasce no registo, com a senha da empresa: ativá-la aqui saltava a aprovação) |

A verificação bloqueia as contas ADMIN ativas na base de dados até ao fim do pedido: dois administradores a desativarem-se um ao outro ao mesmo tempo nunca deixam o sistema sem ADMIN (o segundo pedido recebe o 422).

**Como testar:** desativar um supervisor → `GET /api/me` com o token dele → 403 → ativar → 200.

---

## `POST /api/usuarios/instituicao` — Criar conta da coordenação

**Acesso:** ADMIN.

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nomeCompleto` | texto | sim | Máx. 150 |
| `email` | texto | sim | Email válido, máx. 254, único (guardado em minúsculas) |

```json
{ "nomeCompleto": "Coordenação de Estágios", "email": "coord@insutec.ao" }
```

**Resposta `201 Created`**

```json
{
  "id": 2,
  "nomeCompleto": "Coordenação de Estágios",
  "email": "coord@insutec.ao",
  "papel": "INSTITUICAO",
  "senhaTemporaria": "aB3dEf7hJk9m",
  "credenciaisEnviadas": false
}
```

> A `senhaTemporaria` aparece **só nesta resposta**. Se se perder, usa-se `repor-senha`.

> **Fase 6:** com o email ligado, a senha vai por email ao dono e a resposta traz `"senhaTemporaria": null` e `"credenciaisEnviadas": true`. Com o email desligado ou em falha, vem como acima, com `"credenciaisEnviadas": false`. Ver [notificacoes.md](notificacoes.md#credenciais-por-email).

A conta fica ligada à instituição do autor (INSUTEC, no caso do ADMIN) e com troca de senha obrigatória.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O nome completo é obrigatório.` / `O email é obrigatório.` / `O endereço de email não é válido.` | Validação |
| 409 | `Já existe uma conta associada a este email.` | Email repetido (mesmo com maiúsculas diferentes) |

---

## `POST /api/usuarios/admin` — Criar outro administrador

**Acesso:** ADMIN. **Corpo:** igual a `/instituicao` (`nomeCompleto`, `email`). **Resposta `201 Created`:** como acima, com `"papel": "ADMIN"`.

A senha temporária vai por email (`credenciaisEnviadas: true`); se o email falhar, vem na resposta. No primeiro acesso o dono escolhe uma senha de **12 ou mais caracteres**. A conta fica ligada à instituição de quem a cria.

| Código | Mensagem | Quando |
|---|---|---|
| 403 | `Não tem permissão para executar esta operação.` | Quem pede não é ADMIN |
| 409 | `Já existe uma conta associada a este email.` | Email repetido |

---

## `POST /api/usuarios/{id}/repor-senha` — Repor senha

**Acesso:** ADMIN e INSTITUICAO, com estas regras:

| Quem repõe | De quem pode repor |
|---|---|
| ADMIN | Qualquer conta. Para outro **ADMIN**, envia um link de redefinição (abaixo) em vez de uma senha temporária |
| INSTITUICAO | Só ESTUDANTES e ORIENTADORES **da sua instituição** |

Para supervisores, a empresa usa a sua própria rota ([supervisores.md](supervisores.md)).

**Corpo:** nenhum.

**Resposta `200 OK`**

```json
{ "usuarioId": 7, "senhaTemporaria": "Xy4mN8pQr2sT", "credenciaisEnviadas": false }
```

> **Fase 6:** com o email ligado, a senha vai por email ao dono e a resposta traz `"senhaTemporaria": null` e `"credenciaisEnviadas": true`. Com o email desligado ou em falha, vem como acima, com `"credenciaisEnviadas": false`. Ver [notificacoes.md](notificacoes.md#credenciais-por-email).

A conta volta a ter troca de senha obrigatória. A senha anterior deixa de funcionar.

### Alvo ADMIN: link de redefinição

A senha de um administrador nunca aparece a quem a repõe. Em vez disso:

1. É gerado um link de **uso único**, válido **24 horas** (só o hash do token fica guardado; um pedido novo anula os anteriores).
2. O link vai **por email** para o ADMIN alvo: `FRONTEND_URL/redefinir-senha?token=…`.
3. O dono define a senha nova nessa página (`POST /api/auth/redefinir-senha`, ver [autenticacao.md](autenticacao.md)).
4. Até lá, **a senha atual continua a funcionar**.

Resposta `200 OK`: `{ "usuarioId": 2, "senhaTemporaria": null, "credenciaisEnviadas": true }`. Fica `SENHA_REPOSTA` no [registo de acessos](seguranca.md).

| Código | Mensagem | Quando |
|---|---|---|
| 403 | `Não tem permissão para repor a senha desta conta.` | Quem pede não é ADMIN |
| 422 | `Use "Alterar senha" para a sua própria conta.` | O alvo é o próprio |
| 422 | `O email não está ligado: não é possível enviar o link de redefinição.` | `MAIL_HOST` vazio |
| 502 | `Não foi possível enviar o email. Tente mais tarde.` | O email falhou (o link não fica criado) |

| Código | Mensagem | Quando |
|---|---|---|
| 403 | `Não tem permissão para repor a senha desta conta.` | A coordenação tenta um ADMIN ou uma conta que não é estudante/orientador da sua instituição |
| 404 | `Utilizador não encontrado.` | ID inexistente |

## Mudança do email de entrada, confirmada por link (2026-11-21)

Decisão do utilizador: o email de entrada só muda depois de a pessoa confirmar pelo link enviado ao email novo.

| Verbo | Rota | Quem | Faz |
|---|---|---|---|
| POST | `/api/usuarios/{id}/email` | quem gere a conta | `{ "emailNovo": "…" }` → pedido pendente; link (24 h, uso único) ao email novo; aviso ao antigo |
| DELETE | `/api/usuarios/{id}/email` | quem gere a conta | Cancela o pedido pendente (204) |
| POST | `/api/auth/confirmar-email` | pública | `{ "token": "…" }` → muda o email (204) |

**Quem gere:** a empresa os seus supervisores; a coordenação os orientadores e estudantes da sua instituição; o ADMIN responsáveis de empresas, contas da coordenação, outros ADMIN e estudantes (nunca a própria conta). Outro caso → 404 `Conta não encontrada.`

| Código | Mensagem |
|---|---|
| 409 | `Este email já está em uso.` (outra conta ou pedido pendente de outra conta; também ao confirmar) |
| 422 | `É o email atual da conta.` · `O email não está ligado: não é possível confirmar o novo email.` |
| 400 | `Este link já não é válido. Peça a quem gere a sua conta que o envie de novo.` (usado, expirado, anulado ou inventado) |
| 502 | `Não foi possível enviar o email. Tente mais tarde.` (o pedido é desfeito) |

Até confirmar, a conta entra com o email antigo. Um pedido novo anula o anterior. Ao confirmar: se a conta é o responsável de uma empresa, o `emailContacto` acompanha; o dono recebe o aviso `EMAIL_ALTERADO` no sino. As respostas de supervisor, orientador, estudante e empresa trazem `emailPendente`.
