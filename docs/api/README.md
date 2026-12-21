# Guia da API — como testar

Esta página explica tudo o que é comum a todas as rotas. Cada módulo tem depois a sua página com o detalhe de cada rota.

- **URL base (desenvolvimento):** `http://localhost:8080` (ou a porta definida em `SERVER_PORT`)
- **Formato:** JSON, exceto o envio de ficheiros (`multipart/form-data`) e os downloads (PDF e Excel)
- **Datas:** formato ISO-8601. Datas com hora em UTC (`2026-10-27T14:03:11.512Z`), datas simples como `2026-12-31`.

## Índice de módulos

| Módulo | Página | Rotas |
|---|---|---|
| Autenticação | [autenticacao.md](autenticacao.md) | login, alterar senha |
| Utilizador autenticado | [me.md](me.md) | `GET /api/me` |
| Gestão de contas (admin) | [contas.md](contas.md) | `/api/usuarios` |
| Cursos | [cursos.md](cursos.md) | `/api/cursos` |
| Orientadores | [orientadores.md](orientadores.md) | `/api/orientadores` |
| Estudantes (coordenação) | [estudantes.md](estudantes.md) | `/api/estudantes` |
| Perfil do estudante | [perfil-estudante.md](perfil-estudante.md) | `/api/estudantes/me/...`, `/api/competencias` |
| Documentos | [documentos.md](documentos.md) | `/api/tipos-documento`, `/api/estudantes/me/documentos`, `/api/documentos`; declarações do INSUTEC e tipos sem validação |
| Ano letivo | [anos-letivos.md](anos-letivos.md) | `/api/anos-letivos` |
| Documentos de apoio | [documentos-apoio.md](documentos-apoio.md) | `/api/documentos-apoio` |
| Estágio externo | [estagios-externos.md](estagios-externos.md) | `/api/estagios-externos/pedidos` |
| Painel da coordenação | [painel.md](painel.md) | `/api/painel/coordenacao` |
| Definições da instituição | [instituicao.md](instituicao.md) | `/api/instituicao/definicoes` |
| Painel do ADMIN | [painel-admin.md](painel-admin.md) | `/api/painel/admin`, `/api/painel/admin/emails-falhados` |
| Falhas em segundo plano | [falhas.md](falhas.md) | `/api/admin/falhas` |
| Estatísticas do ano letivo | [estatisticas.md](estatisticas.md) | `/api/estatisticas/coordenacao` |
| Relatórios (PDF e Excel) | [relatorios.md](relatorios.md) | `/api/relatorios/empresa` |
| Carta de estágio | [cartas.md](cartas.md) | `/api/cartas`, `/api/coordenadores-curso`, `/api/publico/cartas/{codigo}` |
| Empresas | [empresas.md](empresas.md) | `/api/empresas` |
| Supervisores | [supervisores.md](supervisores.md) | `/api/empresas/me/supervisores` |
| Vagas | [vagas.md](vagas.md) | `/api/vagas` |
| Candidaturas | [candidaturas.md](candidaturas.md) | `/api/vagas/{id}/candidaturas`, `/api/candidaturas` |
| Compatibilidade, recomendações e IA | [ia.md](ia.md) | `/api/vagas/recomendadas`, `/api/vagas/{id}/compatibilidade`, `/api/candidaturas/{id}/compatibilidade`, `/api/ia` |
| Avaliação do estágio | [avaliacoes.md](avaliacoes.md) | `/api/estagios/{id}/avaliacao/...`, `/api/avaliacoes` |
| Estágio e acompanhamento | [estagios.md](estagios.md) | `/api/estagios`, `/api/registos`, `/api/dias-especiais`, `/api/observacoes`, `/api/pedidos-interrupcao` |
| Plano de atividades | [atividades.md](atividades.md) | `/api/planos-modelo`, `/api/estagios/{id}/atividades`, `/api/atividades` |
| Notificações | [notificacoes.md](notificacoes.md) | `/api/notificacoes` (avisos, contagem, lidos, tempo real), credenciais por email |
| Segurança: registo de acessos e bloqueios (admin) | [seguranca.md](seguranca.md) | `/api/seguranca/acessos`, `/api/seguranca/bloqueios` |
| Saúde da aplicação | — | `GET /actuator/health` (público) → `{"status":"UP"}` |

---

## 1. Como ler cada rota

Cada rota está descrita com o mesmo formato:

> ### `VERBO /caminho/{variavel}` — o que faz
> **Acesso:** papéis que podem usar (ou "público").
> **Parâmetros / corpo:** tabela com cada campo, tipo, se é obrigatório e as regras.
> **Resposta de sucesso:** código e exemplo.
> **Erros:** código, mensagem exata e quando acontece.

Tipos usados nas tabelas: **texto**, **número** (inteiro), **booleano** (`true`/`false`), **data** (`AAAA-MM-DD`),
**lista** (`[ ... ]`), **enum** (só aceita os valores indicados, em maiúsculas).

## 2. Testar com o Postman (passo a passo, sem programar)

### 2.1 Preparar

1. Instalar o [Postman](https://www.postman.com/downloads/) e abri-lo.
2. Criar um **Environment** (canto superior direito → *Environments* → `+`), chamado `Gestão Estágios local`, com as variáveis:

   | Variável | Valor inicial |
   |---|---|
   | `base` | `http://localhost:8080/api` |
   | `token` | (vazio) |

3. Selecionar esse environment no canto superior direito.

### 2.2 Fazer login e guardar o token

1. Novo pedido (`+`). À esquerda do endereço, escolher o verbo **POST**.
2. Endereço: `{{base}}/auth/login`
3. Separador **Body** → **raw** → no menu à direita escolher **JSON** → escrever:
   ```json
   { "identificador": "admin@insutec.ao", "senha": "a senha do .env" }
   ```
4. Clicar **Send**. A resposta (em baixo) tem um campo `token`.
5. Copiar o valor do `token` (sem aspas) para a variável `token` do environment.

   *Atalho:* no separador **Scripts → Post-response** do pedido de login, colar
   `pm.environment.set("token", pm.response.json().token);` e o token passa a ser guardado sozinho a cada login.

### 2.3 Usar o token nos outros pedidos

Em cada pedido protegido: separador **Authorization** → *Auth Type* **Bearer Token** → *Token* `{{token}}`.

*Dica:* configurar isto uma vez numa **Collection** (pasta) e, em cada pedido, escolher *Inherit auth from parent*.

### 2.4 Enviar um ficheiro (CV, documentos)

1. Verbo **POST**, endereço por exemplo `{{base}}/estudantes/me/cv`.
2. Separador **Body** → **form-data**.
3. Em *Key* escrever `ficheiro`; passar o rato sobre a célula e mudar o tipo de *Text* para **File**.
4. Em *Value* escolher o PDF no computador.
5. **Send**.

### 2.5 Descarregar um PDF

Fazer o pedido GET normalmente e, na resposta, escolher **Save response → Save to a file**.

### 2.6 Vários utilizadores ao mesmo tempo

Criar uma variável por papel (`tokenAdmin`, `tokenCoord`, `tokenEstudante`, `tokenEmpresa`…) e escolher qual usar em cada pedido.
Assim pode alternar entre utilizadores sem repetir o login.

## 3. Testar com curl (linha de comandos)

```bash
API=http://localhost:8080/api

# Login
curl -s -X POST $API/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"identificador":"admin@insutec.ao","senha":"SenhaDoEnv"}'

# Guardar o token numa variável (copiar da resposta)
TOKEN=eyJhbGciOi...

# Pedido autenticado
curl -s $API/me -H "Authorization: Bearer $TOKEN"

# Ver também o código de estado e os cabeçalhos
curl -i $API/me -H "Authorization: Bearer $TOKEN"

# Enviar um ficheiro
curl -s -X POST $API/estudantes/me/cv -H "Authorization: Bearer $TOKEN" \
  -F "ficheiro=@/caminho/cv.pdf;type=application/pdf"

# Descarregar um ficheiro
curl -s $API/estudantes/me/cv -H "Authorization: Bearer $TOKEN" -o cv.pdf
```

## 4. Autenticação

1. `POST /api/auth/login` devolve um `token` (válido **1 hora e meia**).
2. Todas as rotas que não são públicas exigem o cabeçalho:
   ```
   Authorization: Bearer <token>
   ```
3. **Troca de senha obrigatória:** se o login devolver `"alteracaoSenhaObrigatoria": true`, todas as rotas dão **403**
   até se chamar `POST /api/auth/alterar-senha`. Essa rota devolve um **token novo**, que é o que se usa a partir daí.
4. Uma conta desativada fica bloqueada **no pedido seguinte** (403), mesmo com o token ainda válido.
5. Quando o token expira, as rotas dão **401**: basta fazer login outra vez.

**Rotas públicas** (não precisam de token): `POST /api/auth/login`, `POST /api/empresas`, `POST /api/empresas/ativar-conta`, `GET /actuator/health`.

## 5. Erros

### 5.1 Formato

A maioria dos erros vem com um corpo JSON com uma mensagem em português, pronta a mostrar ao utilizador:

```json
{ "mensagem": "Já existe uma conta associada a este email." }
```

**Exceção:** os erros da camada de segurança (token ausente/inválido/expirado, senha por trocar, conta desativada)
vêm **sem corpo**. Só o código e o cabeçalho `WWW-Authenticate` indicam o motivo:

| Situação | Código | Cabeçalho `WWW-Authenticate` contém |
|---|---|---|
| Sem token | 401 | `Bearer resource_metadata=...` |
| Token mal formado, assinatura errada ou expirado | 401 | `error="invalid_token"` |
| Senha por trocar, ou conta desativada/bloqueada | 403 | `error="insufficient_scope"` |

### 5.2 Códigos usados

| Código | Significa | Exemplos |
|---|---|---|
| **400** | Dados em falta ou mal escritos | Campo obrigatório vazio; texto demasiado longo; JSON mal formado; valor de enum inválido (`"disponibilidade":"ONLINE"`); falta o campo `ficheiro` no multipart. Mensagem: a do **primeiro** campo inválido, ou "O pedido contém dados em falta ou num formato inválido." |
| **401** | Não autenticado | Sem token, token expirado, login com credenciais erradas |
| **403** | Sem permissão | Papel errado ("Não tem permissão para executar esta operação."), senha por trocar, conta desativada, vaga de outra empresa |
| **404** | Não encontrado | ID inexistente, ou recurso de outra empresa/instituição (para não revelar que existe) |
| **409** | Conflito | Email, NIF, nº de estudante ou nome repetido; dois pedidos ao mesmo registo ao mesmo tempo ("Os dados foram alterados por outro pedido. Atualize e tente novamente.") |
| **413** | Ficheiro demasiado grande | "O ficheiro excede o limite de 5 MB." |
| **415** | Formato do corpo errado | Enviar JSON a uma rota de ficheiros (tem de ser `multipart/form-data`) |
| **422** | Regra de negócio | Documento já validado; PDF falso; link sem `https://`; vaga com data-limite passada |

Em cada página de módulo estão as mensagens exatas de cada rota.

### 5.3 Particularidades

- **Ordem das verificações:** os dados do corpo são validados **antes** do papel. Um pedido com dados inválidos
  feito por um papel sem permissão recebe **400**; com dados válidos recebe **403**.
- **Rota inexistente:** dá **404** `Rota não encontrada.`, com ou sem token. As rotas que existem continuam a dar **401** sem token (incluindo com o método HTTP errado).
- **415 e 404 de rota inexistente** usam o formato de erro padrão do Spring, e não `{"mensagem": ...}`:
  ```json
  { "timestamp": "2026-10-27T14:38:16.875Z", "status": 415, "error": "Unsupported Media Type", "path": "/api/estudantes/me/cv" }
  ```

## 6. Paginação

As rotas de listas paginadas aceitam estes parâmetros (todos opcionais):

| Parâmetro | Exemplo | Significado |
|---|---|---|
| `page` | `0` | Número da página, **a começar em 0** |
| `size` | `10` | Itens por página (cada rota tem o seu valor por omissão) |
| `sort` | `nome,asc` ou `criadoEm,desc` | Ordenação por um campo da entidade |

Exemplo: `GET /api/orientadores?page=1&size=5&sort=id,desc`

Formato da resposta:

```json
{
  "content": [ { "...": "itens da página" } ],
  "totalElements": 42,
  "totalPages": 5,
  "number": 0,
  "size": 10,
  "first": true,
  "last": false,
  "numberOfElements": 10,
  "empty": false,
  "pageable": { "...": "..." },
  "sort": { "...": "..." }
}
```

O que interessa normalmente: `content` (os itens), `totalElements` (total), `totalPages` e `number` (página atual).

## 7. Percurso de teste recomendado

Esta ordem testa tudo de ponta a ponta; cada passo usa o anterior. Os detalhes estão nas páginas de cada módulo.

| # | Quem | O que fazer | Página |
|---|---|---|---|
| 1 | ADMIN | Login com os dados do `.env` → `alterar-senha` | [autenticacao](autenticacao.md) |
| 2 | ADMIN | Criar a conta da coordenação → guardar a `senhaTemporaria` | [contas](contas.md) |
| 3 | Coordenação | Login → `alterar-senha` | [autenticacao](autenticacao.md) |
| 4 | Coordenação | Criar um curso | [cursos](cursos.md) |
| 5 | Coordenação | Criar um orientador | [orientadores](orientadores.md) |
| 6 | Coordenação | Criar um estudante com o curso → guardar a `senhaTemporaria` | [estudantes](estudantes.md) |
| 7 | Coordenação | Criar 2 tipos de documento obrigatórios | [documentos](documentos.md) |
| 8 | Estudante | Login com o nº de estudante → `alterar-senha` | [autenticacao](autenticacao.md) |
| 9 | Estudante | Preencher o perfil, competências, CV | [perfil-estudante](perfil-estudante.md) |
| 10 | Estudante | Enviar os 2 documentos | [documentos](documentos.md) |
| 11 | Coordenação | Fila de pendentes → rejeitar um, validar o outro | [documentos](documentos.md) |
| 12 | Estudante | Reenviar o rejeitado; coordenação valida-o | [documentos](documentos.md) |
| 13 | Estudante | `GET /me/perfil` → `completude.percentagem = 100` e `documentacao.documentosValidados = true` | [perfil-estudante](perfil-estudante.md) |
| 14 | Orientador | Login → `alterar-senha` → ver o perfil e o CV do estudante | [estudantes](estudantes.md) |
| 15 | Empresa | Registar (sem token) | [empresas](empresas.md) |
| 16 | ADMIN | Aprovar a empresa → copiar o `token` do `linkAtivacao` | [empresas](empresas.md) |
| 17 | Empresa | `ativar-conta` → login com o email de contacto | [empresas](empresas.md) |
| 18 | Empresa | Criar vaga → publicar | [vagas](vagas.md) |
| 19 | Estudante | Ver vagas publicadas | [vagas](vagas.md) |
| 20 | Empresa | Criar supervisor; supervisor faz login e troca a senha | [supervisores](supervisores.md) |
| 21 | ADMIN | Lista central de contas, filtros, desativar o supervisor e confirmar que fica bloqueado | [contas](contas.md) |
| 22 | Empresa | Definir competências e cursos-alvo da vaga (Fase 3) | [vagas](vagas.md) |
| 23 | Estudante | Vagas recomendadas e detalhe da compatibilidade (com o serviço de IA ligado) | [ia](ia.md) |

O script `bash scripts/e2e-fase1.sh` faz este percurso automaticamente (ver [6. Testes](../06-testes.md)).
