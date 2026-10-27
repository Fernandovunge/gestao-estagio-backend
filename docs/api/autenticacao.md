# Autenticação — `/api/auth`

[← Guia da API](README.md)

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| POST | `/api/auth/login` | Público | Entrar e obter o token |
| POST | `/api/auth/alterar-senha` | Qualquer conta autenticada (mesmo com senha por trocar) | Trocar a senha e obter um token novo |

---

## `POST /api/auth/login` — Entrar

**Acesso:** público (sem token).

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `identificador` | texto | sim | **Email** ou **nº de estudante**. Máx. 254 caracteres. Não distingue maiúsculas/minúsculas. Espaços no início e no fim são ignorados. |
| `senha` | texto | sim | Máx. 72 caracteres |

```json
{ "identificador": "INF2026A01", "senha": "k7Pq2xRmZt9a" }
```

**Como o sistema procura a conta:** primeiro tenta o identificador como nº de estudante; se não encontrar, procura-o como email.

**Resposta `200 OK`**

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOi...",
  "tipoToken": "Bearer",
  "expiracaoEmSegundos": 3600,
  "alteracaoSenhaObrigatoria": true,
  "papeis": ["ESTUDANTE"]
}
```

| Campo | Significado |
|---|---|
| `token` | O token a enviar em `Authorization: Bearer <token>` |
| `tipoToken` | Sempre `Bearer` |
| `expiracaoEmSegundos` | Validade do token (3600 = 1 hora) |
| `alteracaoSenhaObrigatoria` | Se `true`, a única rota disponível é `alterar-senha` |
| `papeis` | Papéis da conta |

**Erros**

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O identificador é obrigatório.` / `A senha é obrigatória.` | Campo vazio |
| 400 | `A senha não pode exceder 72 caracteres.` | Senha longa |
| 401 | `Credencias inválidas ou conta indisponivel` | Identificador não existe, senha errada, conta desativada ou bloqueada, ou empresa que ainda não ativou a conta. A mensagem é sempre a mesma, de propósito, para não revelar qual destes casos é. |

**Como testar**

1. Login com os dados do ADMIN do `.env` → 200 com `alteracaoSenhaObrigatoria: true` (primeiro acesso).
2. Mesma senha com uma letra trocada → 401.
3. Estudante: login com o nº de estudante **em minúsculas** → 200 (não distingue maiúsculas).
4. Estudante: login com o nº de estudante como senha → 401 (a senha inicial é a temporária).

---

## `POST /api/auth/alterar-senha` — Trocar a senha

**Acesso:** qualquer conta com token válido, **mesmo que a senha ainda esteja por trocar** (é a única rota que o permite).

**Cabeçalho:** `Authorization: Bearer <token do login>`

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `senhaAtual` | texto | sim | Até 72 caracteres (sem mínimo, porque é comparada com a guardada). A senha temporária ou a senha atual. |
| `novaSenha` | texto | sim | 8 a 72 caracteres. Diferente da atual. |

```json
{ "senhaAtual": "k7Pq2xRmZt9a", "novaSenha": "MinhaSenhaNova#2026" }
```

**Resposta `200 OK`** — mesmo formato do login, com um **token novo** e `alteracaoSenhaObrigatoria: false`:

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOi...",
  "tipoToken": "Bearer",
  "expiracaoEmSegundos": 3600,
  "alteracaoSenhaObrigatoria": false,
  "papeis": ["ESTUDANTE"]
}
```

> **Importante:** usar o token novo a partir daqui. O token antigo continua com a marca de troca pendente e dá 403 em todas as rotas.

**Erros**

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `A senha atual é obrigatória.` / `É obrigatório informar a nova senha` | Campo vazio |
| 400 | `Uma senha válida deve conter entre 8 a 72 caracteres.` | `novaSenha` fora do tamanho |
| 400 | `A senha atual não pode exceder 72 caracteres.` | `senhaAtual` com mais de 72 caracteres |
| 401 | (sem corpo) | Sem token ou token inválido/expirado |
| 404 | `A conta de utilizador não foi encontrada` | A conta do token já não existe |
| 422 | `A senha atual está incorreta.` | `senhaAtual` errada |
| 422 | `A nova senha deve ser diferente da senha atual.` | Nova igual à atual |
| 422 | `A conta não está disponivel para está operação.` | Conta desativada ou bloqueada |

**Como testar**

1. Login com a senha temporária → copiar o token.
2. `GET /api/me` com esse token → **403** (senha por trocar).
3. `alterar-senha` → 200 → copiar o **novo** token.
4. `GET /api/me` com o novo token → 200.
5. Repetir `alterar-senha` com `novaSenha` igual à atual → 422.
