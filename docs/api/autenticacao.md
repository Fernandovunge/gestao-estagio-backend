# Autenticação — `/api/auth`

[← Guia da API](README.md)

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| POST | `/api/auth/login` | Público | Entrar e obter o token |
| POST | `/api/auth/alterar-senha` | Qualquer conta autenticada (mesmo com senha por trocar) | Trocar a senha e obter um token novo |
| POST | `/api/auth/redefinir-senha` | Público | Definir a senha nova com o link recebido por email |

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

**Proteção contra tentativas repetidas**

- **5 falhas seguidas** no mesmo identificador (email ou nº, sem distinguir maiúsculas) **bloqueiam-no durante 15 minutos**. A falha que bloqueia e as tentativas durante o bloqueio (até com a senha certa) dão **429** com a hora a que pode tentar de novo e os segundos que faltam, para a pessoa não continuar a tentar às cegas.
- Conta como falha: identificador que não existe ou senha errada. Uma senha certa numa conta desativada não conta.
- As falhas recomeçam do zero se passarem 15 minutos sem novas falhas, depois de um login certo, ou quando o ADMIN (ou a coordenação) **repõe a senha** da conta.
- Um identificador que não existe também fica "bloqueado" (e recebe o mesmo 429): assim não se descobre que emails têm conta. Pela mesma razão o login demora o mesmo tempo quer a conta exista quer não.
- **No máximo 20 pedidos por minuto por IP** a esta rota (e outros 20 a `alterar-senha`). Os pedidos a mais recebem **429**.
- Todas as tentativas ficam no [registo de acessos](seguranca.md).
- Os valores são configuráveis em `app.seguranca` (ver [05 — Instalação](../05-instalacao-e-configuracao.md)).

**Contas de gestão (ADMIN e coordenação) com senha antiga curta:** se a senha tiver menos de 12 caracteres, o login responde 200 mas com `alteracaoSenhaObrigatoria: true`, e a conta só volta a funcionar depois de trocar a senha.

**Resposta `200 OK`**

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOi...",
  "tipoToken": "Bearer",
  "expiracaoEmSegundos": 5400,
  "alteracaoSenhaObrigatoria": true,
  "papeis": ["ESTUDANTE"]
}
```

| Campo | Significado |
|---|---|
| `token` | O token a enviar em `Authorization: Bearer <token>` |
| `tipoToken` | Sempre `Bearer` |
| `expiracaoEmSegundos` | Validade do token (5400 = 1 hora e meia) |
| `alteracaoSenhaObrigatoria` | Se `true`, a única rota disponível é `alterar-senha` |
| `papeis` | Papéis da conta |

**Erros**

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O identificador é obrigatório.` / `A senha é obrigatória.` | Campo vazio |
| 400 | `A senha não pode exceder 72 caracteres.` | Senha longa |
| 401 | `Credencias inválidas ou conta indisponivel` | Identificador não existe, senha errada, conta desativada ou bloqueada pelo ADMIN, ou empresa que ainda não ativou a conta. A mensagem é sempre a mesma, de propósito, para não revelar qual destes casos é. |
| 429 | `Demasiadas tentativas falhadas. Por segurança, só pode tentar de novo às 05:03.` | Identificador suspenso pelas falhas seguidas (a falha que o suspende e as tentativas seguintes). A hora é a de Luanda. Corpo: `{ "mensagem": "…", "segundos": 840 }`; o cabeçalho `Retry-After` traz os mesmos segundos. |
| 429 | `Demasiadas tentativas. Tente novamente dentro de instantes.` | Mais de 20 pedidos no mesmo minuto vindos do mesmo IP. Também traz `segundos` no corpo e `Retry-After`. |

**Como testar**

1. Login com os dados do ADMIN do `.env` → 200 com `alteracaoSenhaObrigatoria: true` (primeiro acesso).
2. Mesma senha com uma letra trocada → 401.
3. Estudante: login com o nº de estudante **em minúsculas** → 200 (não distingue maiúsculas).
4. Estudante: login com o nº de estudante como senha → 401 (a senha inicial é a temporária).
5. Errar a senha 5 vezes seguidas → a 6.ª tentativa, mesmo com a senha certa, dá 401. Esperar 15 minutos (ou pedir ao ADMIN para repor a senha) → volta a entrar.
6. Fazer 21 pedidos de login em menos de um minuto → o 21.º dá 429.

---

## `POST /api/auth/alterar-senha` — Trocar a senha

**Acesso:** qualquer conta com token válido, **mesmo que a senha ainda esteja por trocar** (é a única rota que o permite).

**Cabeçalho:** `Authorization: Bearer <token do login>`

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `senhaAtual` | texto | sim | Até 72 caracteres (sem mínimo, porque é comparada com a guardada). A senha temporária ou a senha atual. |
| `novaSenha` | texto | sim | 8 a 72 caracteres; **12 a 72 para ADMIN e coordenação (INSTITUICAO)**. Diferente da atual. |

```json
{ "senhaAtual": "k7Pq2xRmZt9a", "novaSenha": "MinhaSenhaNova#2026" }
```

**Resposta `200 OK`** — mesmo formato do login, com um **token novo** e `alteracaoSenhaObrigatoria: false`:

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOi...",
  "tipoToken": "Bearer",
  "expiracaoEmSegundos": 5400,
  "alteracaoSenhaObrigatoria": false,
  "papeis": ["ESTUDANTE"]
}
```

> **Importante:** usar o token novo a partir daqui. O token antigo continua com a marca de troca pendente e dá 403 em todas as rotas.

**Erros**

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `A senha atual é obrigatória.` / `É obrigatório informar a nova senha` | Campo vazio |
| 400 | `A senha atual não pode exceder 72 caracteres.` | `senhaAtual` com mais de 72 caracteres |
| 401 | (sem corpo) | Sem token ou token inválido/expirado |
| 404 | `A conta de utilizador não foi encontrada` | A conta do token já não existe |
| 422 | `A senha atual está incorreta.` | `senhaAtual` errada |
| 422 | Uma das mensagens da [senha forte](#senha-forte-2026-11-20) | `novaSenha` não cumpre a regra (12 caracteres no mínimo para ADMIN e INSTITUICAO) |
| 429 | `Demasiadas tentativas. Tente novamente dentro de instantes.` | Mais de 20 pedidos por minuto do mesmo IP |
| 422 | `A nova senha deve ser diferente da senha atual.` | Nova igual à atual |
| 422 | `A conta não está disponivel para está operação.` | Conta desativada ou bloqueada |

**Como testar**

1. Login com a senha temporária → copiar o token.
2. `GET /api/me` com esse token → **403** (senha por trocar).
3. `alterar-senha` → 200 → copiar o **novo** token.
4. `GET /api/me` com o novo token → 200.
5. Repetir `alterar-senha` com `novaSenha` igual à atual → 422.
6. Com uma conta da coordenação, `novaSenha` = `Curta#2026` (10 caracteres) → 422; com um estudante → 200.

---

## `POST /api/auth/redefinir-senha` — Definir a senha com o link

**Acesso:** público (o link prova quem é). Conta no limite de 20 pedidos por minuto por IP, como o login.

O link chega por email quando um administrador repõe a senha de **outro administrador** ([contas.md](contas.md#alvo-admin-link-de-redefinição)): `FRONTEND_URL/redefinir-senha?token=…`.

```json
{ "token": "Q2x4b3l9…", "novaSenha": "UmaSenhaNova#2026" }
```

**Resposta `204 No Content`.** A senha nova fica ativa, a troca obrigatória é desligada, o link deixa de valer, um bloqueio por falhas em curso termina e fica `SENHA_ALTERADA` no registo de acessos.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `Este link já não é válido. Peça outro a um administrador.` | Token inexistente, já usado, anulado por um pedido mais novo ou com mais de 24 horas |
| 400 | `A senha deve ter pelo menos 12 caracteres para contas de administração e coordenação.` | Senha curta |
| 400 | `Uma senha válida deve conter entre 8 a 72 caracteres.` | Validação |
| 429 | `Demasiadas tentativas. Tente novamente dentro de instantes.` | Mais de 20 pedidos por minuto do mesmo IP |
## Senha forte (2026-11-20)

Aplica-se sempre que alguém escolhe uma senha:
- `alterar-senha` (primeiro acesso e troca);
- `redefinir-senha`;
- `POST /api/empresas/ativar-conta`;
- o ADMIN inicial da configuração. Se a senha for fraca, a conta não é criada e o motivo fica no log, sem a senha.

As regras verificam-se por ordem, e a resposta é **422** com a mensagem da primeira que falha:

| # | Regra | Mensagem |
|---|---|---|
| 1 | Entre 8 e 72 caracteres (12 para ADMIN e INSTITUICAO) | `A senha deve ter entre {min} e 72 caracteres.` |
| 2 | Uma maiúscula e uma minúscula | `A senha precisa de uma letra maiúscula e de uma minúscula.` |
| 3 | Um algarismo | `A senha precisa de um algarismo.` |
| 4 | Um símbolo (nem letra, nem algarismo, nem espaço) | `A senha precisa de um símbolo (por exemplo # ! @ ?).` |
| 5 | Sem 4 caracteres seguidos repetidos ou em sequência (`aaaa`, `1234`, `dcba`), sem distinguir maiúsculas | `A senha não pode ter sequências nem repetições (por exemplo 1234, abcd, aaaa).` |
| 6 | Não contém partes do nome nem do email (antes do `@`) com 4 ou mais letras, sem distinguir maiúsculas nem acentos | `A senha não pode conter o seu nome nem o seu email.` |

As senhas temporárias geradas pelo sistema cumprem sempre estas regras: 12 caracteres, com símbolos de `# @ ! ? % + =`. As contas que já existem só são obrigadas a cumprir a regra na próxima troca de senha. O frontend mostra as regras ao vivo (`regras-senha.ts`).

## `POST /api/auth/confirmar-email` — Confirmar o email novo (pública, 2026-11-21)

Ver [contas.md](contas.md#mudança-do-email-de-entrada-confirmada-por-link-2026-11-21). Conta para o limite de pedidos por IP, como o login.
