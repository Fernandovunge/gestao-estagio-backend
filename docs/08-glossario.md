# 8. Glossário

| Termo | Significado simples |
|---|---|
| **API** | Conjunto de "endereços" que um programa disponibiliza para outros programas lhe pedirem coisas. Aqui, o frontend pede dados ao backend através da API. |
| **REST** | Estilo de API em que cada endereço representa uma coisa (ex.: `/api/cursos`) e o **verbo** diz o que fazer com ela. |
| **Backend** | A parte do sistema que não se vê: guarda dados, aplica regras e responde a pedidos. |
| **Frontend** | A parte que se vê: os ecrãs no browser. |
| **Endpoint / rota** | Um endereço da API, por exemplo `POST /api/auth/login`. |
| **Verbo HTTP** | A ação pedida: **GET** = consultar · **POST** = criar ou executar uma ação · **PUT** = substituir todos os dados · **PATCH** = alterar só uma parte (ex.: ativar) · **DELETE** = apagar. |
| **URL base** | O início comum de todos os endereços, ex.: `http://localhost:8080`. |
| **Path variable** | Parte variável do endereço, escrita como `{id}`. Em `/api/cursos/{id}`, para o curso 3 escreve-se `/api/cursos/3`. |
| **Query parameter** | Opções no fim do endereço, depois de `?`, separadas por `&`. Ex.: `/api/usuarios?papel=ESTUDANTE&ativa=true`. |
| **Corpo (body)** | Os dados enviados com o pedido, normalmente em JSON. |
| **JSON** | Formato de texto para dados: `{"nome": "Ana", "ano": 3}`. Textos entre aspas, números sem aspas, `true`/`false`, `null` = vazio, `[ ]` = lista. |
| **multipart/form-data** | Formato usado para enviar ficheiros (como um formulário com anexo). |
| **Cabeçalho (header)** | Informação extra enviada com o pedido, ex.: `Authorization` e `Content-Type`. |
| **Content-Type** | Cabeçalho que diz o formato do corpo: `application/json` para JSON, `multipart/form-data` para ficheiros. |
| **Token / JWT** | "Cartão de acesso" digital que se recebe no login e se envia em cada pedido. Expira ao fim de 1 hora e meia. |
| **Bearer** | Palavra que antecede o token no cabeçalho: `Authorization: Bearer eyJ...`. |
| **Código de estado (status)** | Número na resposta que diz como correu: **2xx** correu bem, **4xx** o pedido tem um problema, **5xx** erro no servidor. |
| **200 OK** | Correu bem e há dados na resposta. |
| **201 Created** | Foi criado. |
| **204 No Content** | Correu bem, sem dados na resposta. |
| **400 Bad Request** | Dados em falta ou mal escritos. |
| **401 Unauthorized** | Não autenticado: falta o token, está errado ou expirou (ou login falhado). |
| **403 Forbidden** | Autenticado, mas sem permissão (ou falta trocar a senha, ou a conta está desativada). |
| **404 Not Found** | Não existe (ou não pertence a quem pede). |
| **409 Conflict** | Já existe algo igual, ou outro pedido alterou o mesmo registo ao mesmo tempo. |
| **413 Content Too Large** | Ficheiro demasiado grande (mais de 5 MB). |
| **422 Unprocessable Content** | Os dados estão bem escritos, mas violam uma regra do negócio. |
| **Paginação** | Dividir uma lista grande em páginas: `?page=0&size=10` pede a primeira página com 10 itens. |
| **DTO** | Objeto que define o formato de um pedido ou resposta da API. |
| **Entidade** | Classe Java que corresponde a uma tabela da base de dados. |
| **Migration** | Ficheiro SQL numerado que altera a estrutura da base de dados (`V5__estudantes_e_orientadores.sql`). |
| **Flyway** | Ferramenta que aplica as migrations por ordem e regista quais já foram aplicadas. |
| **Transação** | Conjunto de operações que ou corre todo, ou não corre nada. |
| **Hash** | "Impressão digital" irreversível de um texto. As senhas são guardadas como hash (BCrypt), nunca em texto. |
| **SHA-256** | Hash usado para identificar o conteúdo de um ficheiro. |
| **Senha temporária** | Senha gerada pelo sistema para uma conta nova; tem de ser trocada no primeiro acesso. |
| **Papel (role)** | Tipo de utilizador (ADMIN, ESTUDANTE…), que define o que pode fazer. |
| **CORS** | Regra dos browsers que só deixa um site chamar a API se a API o autorizar. Não afeta Postman nem curl. |
| **Embeddings / pgvector** | Representação numérica do significado de um texto, usada pela IA para comparar perfis e vagas; o pgvector guarda-os no PostgreSQL. |
| **e2e (end-to-end)** | Teste que usa o sistema completo, de ponta a ponta, como um utilizador real. |
| **Coordenação** | Neste projeto, as contas com papel `INSTITUICAO` (coordenação de estágios). |
