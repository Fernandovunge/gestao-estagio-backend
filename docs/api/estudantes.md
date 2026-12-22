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
| `telefone` | texto | não | 9 dígitos a começar por 9 ou 2 (pode ter +244); guardado como `+244 923 456 789` |
| `numeroBi` | texto | não | 9 dígitos, 2 letras e 3 dígitos; sem espaços e em maiúsculas; único (409 «Já existe um estudante com este n.º do BI.») |
| `turma` | texto | não | Máx. 30, letras, algarismos e hífen |
| `turno` | `DIURNO` \| `POS_LABORAL` | não | |
| `emergenciaNome` | texto | não | Máx. 150, nome e apelido |
| `emergenciaParentesco` | texto | não | Máx. 50, só letras |
| `emergenciaTelefone` | texto | não | Como `telefone` |

Os campos opcionais (desde 2026-12-22) são os mesmos da edição; em branco ficam vazios.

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

Dados geridos pela coordenação (ou o ADMIN). **Não** altera o nº de estudante (fixo), o **email** (desde 2026-11-21 muda só pelo pedido confirmado por link: `POST /api/usuarios/{id}/email`, ver [contas.md](contas.md)), a senha, o papel nem o estado da conta.

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `nomeCompleto` | texto | sim | Máx. 150 |
| `cursoId` | número | não | Curso ativo da instituição do estudante. Omitir **mantém** o curso atual. |
| `anoCurricular` | número | não | 1 a 6. Omitir **mantém** o ano atual. |
| `telefone` | texto | não | Telefone: 9 dígitos começados por 9 ou 2, `+244` opcional; guarda-se `+244 XXX XXX XXX`. Vazio = `null`. |
| `numeroBi` | texto | não | 9 dígitos + 2 letras + 3 dígitos (ex.: `000000000LA000`); passa a maiúsculas; único |
| `turma` | texto | não | Máx. 30 (ex.: "EISI 4.º A") |
| `turno` | `DIURNO` \| `POS_LABORAL` | não | |
| `emergenciaNome`, `emergenciaParentesco`, `emergenciaTelefone` | texto | não | Nome: nome e apelido, só letras, hífen e apóstrofo (máx. 150); parentesco máx. 50; telefone com a regra acima |

```json
{ "nomeCompleto": "Ana Maria Estudante", "cursoId": 1, "anoCurricular": 4, "telefone": "923 456 789",
  "numeroBi": "000000000LA000", "turma": "EISI 4.º A", "turno": "DIURNO" }
```

**Resposta `200 OK`:** `EstudanteResponse`.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O nome completo é obrigatório` / `O e-mail é obrigatório.` / `O e-mail informado não é válido.` / `O ano curricular deve estar entre 1 e 6.` | Validação |
| 404 | `Estudante não encontrado.` | ID inexistente |
| 400 | `O campo «email» não existe neste pedido.` | Envio do email (já não se muda aqui) |
| 409 | `Já existe um estudante com este n.º do BI.` | BI de outro estudante |
| 422 | `O curso indicado não existe ou está inativo.` | Curso inválido |

---

## `GET /api/estudantes` — Listar

| Parâmetro | Efeito |
|---|---|
| `cursoId` | Só os estudantes deste curso |
| `ativos=true` | Só as contas ativas (o número «Estudantes» do painel da coordenação) |
| `aptos=true` | Só os aptos a candidatar-se: conta ativa, com curso e com todos os documentos obrigatórios que se aplicam à sua fase entregues (pendentes ou validados) — a mesma regra do número «Aptos» do painel |
| `doAno=true` | Os estudantes do ano letivo ativo: conta ativa, curso e sem um estágio já concluído num ano anterior (esses já fizeram o estágio). É o total da colocação por curso e da barra do percurso. Sem ano letivo ativo, a lista vem vazia |
| `comEstagio=true` | Estudantes do ano (como `doAno`) com o estágio do ano: não interrompido e criado no ano letivo ativo ou, mesmo criado antes, ainda em preparação ou em curso — cada um conta uma vez (o anel «Colocação» do painel). Sem ano letivo ativo, a lista vem vazia |
| `semCandidatura=true` | Como `semEstagio`, e sem candidaturas em aberto (`SUBMETIDA`, `EM_ENTREVISTA`, `APROVADA`): a parte «Sem candidatura» do percurso no painel |
| `aCandidatar=true` | Como `semEstagio`, com alguma candidatura em aberto: a parte «A candidatar-se» |
| `semEstagio=true` | Estudantes do ano (como `doAno`) sem o estágio do ano. Sem ano letivo ativo, a lista vem vazia |
| `termo` | Nome ou nº de estudante (contém, sem distinguir maiúsculas), junto com os outros filtros |
| `page`, `size`, `sort` | [Paginação](README.md#6-paginação); 10 por página, ordenados por `numeroEstudante` por omissão |

Sem filtros, devolve todos. Exemplo (os aptos do curso 3): `GET /api/estudantes?cursoId=3&aptos=true`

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

## Atributos novos (2026-11-21)

`EstudanteResponse` traz também `telefone`, `numeroBi`, `turma`, `turno`, `emergenciaNome`, `emergenciaParentesco`, `emergenciaTelefone` e `emailPendente` (email por confirmar, ou `null`). Esta resposta só vai à coordenação e ao ADMIN: o BI nunca chega à empresa, ao supervisor nem ao orientador. O perfil (`/perfil`, e o do candidato para a empresa) traz `turma` e `turno`.
