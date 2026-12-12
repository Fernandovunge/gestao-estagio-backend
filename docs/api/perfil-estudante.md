# Perfil do estudante — `/api/estudantes/me/...` e `/api/competencias`

[← Guia da API](README.md)

Área do **próprio estudante**. Todas as rotas `/me` exigem o papel **ESTUDANTE** e usam sempre o estudante do token.
Os documentos estão em [documentos.md](documentos.md).

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/estudantes/me/perfil` | ESTUDANTE | Ver o perfil, a completude e a situação documental |
| PUT | `/api/estudantes/me/perfil` | ESTUDANTE | Editar os dados pessoais/profissionais e idiomas |
| PUT | `/api/estudantes/me/competencias` | ESTUDANTE | Substituir a lista de competências |
| POST | `/api/estudantes/me/cv` | ESTUDANTE | Enviar ou substituir o CV (PDF) |
| GET | `/api/estudantes/me/cv` | ESTUDANTE | Descarregar o CV |
| DELETE | `/api/estudantes/me/cv` | ESTUDANTE | Apagar o CV |
| GET | `/api/competencias?termo=` | Qualquer conta autenticada | Autocompletar do catálogo de competências |
| POST | `/api/competencias` | EMPRESA | Acrescentar ao catálogo uma competência escrita à mão (numa vaga) |

**Quem edita o quê:**
- **Coordenação:** nome, email, curso, ano curricular (em [estudantes.md](estudantes.md)).
- **Estudante:** resumo, localização, disponibilidade, links, idiomas, competências, CV, documentos.

---

## `GET /api/estudantes/me/perfil` — Ver o meu perfil

**Resposta `200 OK`**

```json
{
  "id": 7,
  "nomeCompleto": "Ana Estudante",
  "email": "ana@insutec.ao",
  "numeroEstudante": "INF2026A01",
  "curso": { "id": 1, "nome": "Engenharia Informática" },
  "anoCurricular": 3,
  "resumo": "Gosto de backend com Java.",
  "localizacao": "Luanda",
  "disponibilidade": "HIBRIDO",
  "aceitaDeslocar": true,
  "areasInteresse": [ { "id": 4, "nome": "Informática e Sistemas de Informação" } ],
  "cvEstado": "CONTA",
  "linkedinUrl": "https://linkedin.com/in/ana",
  "githubUrl": "https://github.com/ana",
  "idiomas": [
    { "idioma": "Inglês", "nivel": "INTERMEDIO" },
    { "idioma": "Português", "nivel": "NATIVO" }
  ],
  "competencias": [
    { "competenciaId": 3, "nome": "Docker", "nivel": 2 },
    { "competenciaId": 1, "nome": "Java", "nivel": 4 },
    { "competenciaId": 2, "nome": "Spring Boot", "nivel": 3 }
  ],
  "cv": { "id": 10, "nomeOriginal": "cv-ana.pdf", "tamanhoBytes": 183442, "criadoEm": "2026-10-27T11:02:00Z" },
  "documentacao": {
    "podeCandidatar": true,
    "documentosValidados": false,
    "obrigatoriosEmFalta": [],
    "pendentes": ["Declaração com notas"],
    "rejeitados": []
  },
  "completude": { "percentagem": 100, "emFalta": [] }
}
```

| Campo | Significado |
|---|---|
| `curso` | `null` se a coordenação ainda não associou um curso |
| `idiomas` | Ordenados por nome |
| `competencias` | Ordenadas por nome; `nivel` de 1 a 5 |
| `cv` | `null` se não há CV |
| `documentacao` | Situação documental (regras em [4. Fluxos](../04-fluxos.md#45-documentos-envio-validação-e-rejeição)). As listas têm **nomes** de tipos de documento. |
| `completude.percentagem` | 0 a 100, a partir de 9 itens (ver [4. Fluxos](../04-fluxos.md#como-se-calcula-a-completude)) |
| `completude.emFalta` | Itens em falta, ex.: `["Resumo", "CV", "Pelo menos 3 competências"]` |

**Erros:** 403 `Não tem permissão para executar esta operação.` (quem não é estudante).

---

## `PUT /api/estudantes/me/perfil` — Editar o meu perfil

> **Substitui tudo:** os campos omitidos ficam vazios. Omitir `idiomas` apaga os idiomas.
> O frontend deve enviar sempre o estado completo do formulário.

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `resumo` | texto | não | Máx. 5000 |
| `localizacao` | texto | não | Máx. 180 |
| `disponibilidade` | enum | não | `PRESENCIAL`, `REMOTO` ou `HIBRIDO` |
| `linkedinUrl` | texto | não | Máx. 255; tem de começar por `https://` |
| `githubUrl` | texto | não | Máx. 255; tem de começar por `https://` |
| `idiomas` | lista | não | Máx. 10. Cada item: `idioma` (texto, obrigatório, máx. 60) e `nivel` (enum obrigatório: `BASICO`, `INTERMEDIO`, `AVANCADO`, `NATIVO`). O mesmo idioma não pode repetir-se (sem distinguir maiúsculas). |
| `aceitaDeslocar` | booleano | não | Fase 3. `true` = aceita deslocar-se para outra cidade ou trabalhar presencialmente; melhora as **preferências de trabalho** na [compatibilidade](ia.md). Omitido = `false` |
| `areasInteresse` | lista de ids | não | 2026-12-10. Até 3 áreas de `GET /api/areas-interesse` (400 `Escolha no máximo 3 áreas.`; id que não existe → 404 `Área de interesse não encontrada.`). Contam no critério **CC04 Interesses profissionais** da [compatibilidade](ia.md). Omitido (`null`) = não mexe; `[]` = nenhuma |

Textos só com espaços são guardados como vazios.

Gravar o perfil, as competências ou o CV marca o perfil para a IA recalcular (alguns segundos depois); ver [ia.md](ia.md).
O texto do CV é extraído automaticamente; um CV digitalizado (imagem, sem texto) ou um PDF que **não parece um CV**
(ex.: um orçamento) é ignorado na compatibilidade.

`cvEstado` (só no perfil do próprio estudante; `null` sem CV e na vista da empresa):

| Valor | Significado |
|---|---|
| `A_VERIFICAR` | O CV acabou de ser enviado e ainda não foi lido (alguns segundos) |
| `CONTA` | É um CV com texto: conta na compatibilidade |
| `SEM_TEXTO` | Sem texto selecionável (digitalizado): não conta |
| `NAO_PARECE_CV` | Não parece um CV ([regra](ia.md#só-um-cv-conta)): não conta; o frontend avisa e sugere «Substituir» |

```json
{
  "resumo": "Gosto de backend com Java.",
  "localizacao": "Luanda",
  "disponibilidade": "HIBRIDO",
  "aceitaDeslocar": true,
  "linkedinUrl": "https://linkedin.com/in/ana",
  "githubUrl": "https://github.com/ana",
  "idiomas": [
    { "idioma": "Português", "nivel": "NATIVO" },
    { "idioma": "Inglês", "nivel": "INTERMEDIO" }
  ]
}
```

**Resposta `200 OK`:** o perfil completo, como no GET.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O resumo não pode exceder 5000 caracteres.` / `A localização não pode exceder 180 caracteres.` / `Pode indicar no máximo 10 idiomas.` / `O idioma é obrigatório.` / `O nível do idioma é obrigatório.` | Validação |
| 400 | `O pedido contém dados em falta ou num formato inválido.` | Valor de enum inválido (ex.: `"disponibilidade":"ONLINE"`) ou JSON mal formado |
| 422 | `O link do LinkedIn deve começar por https://.` / `O link do GitHub deve começar por https://.` | Link sem `https://` |
| 422 | `O idioma "Inglês" está repetido.` | Idioma repetido |

**Como testar:** enviar `{"linkedinUrl":"http://x.ao"}` → 422; enviar o exemplo acima → 200 e `completude.emFalta` deixa de ter "Resumo", "Localização", "Disponibilidade" e "Pelo menos 1 idioma".

---

## `PUT /api/estudantes/me/competencias` — Substituir competências

Envia a lista **final**: as que não forem enviadas são removidas; as novas são acrescentadas; as que já existem ficam com o nível novo.

**Corpo (JSON)**

| Campo | Tipo | Obrigatório | Regras |
|---|---|---|---|
| `competencias` | lista | sim (pode ser `[]` para apagar todas) | Máx. 30 itens |
| `competencias[].nome` | texto | sim | Máx. 80 |
| `competencias[].nivel` | número | sim | 1 a 5 |

```json
{ "competencias": [ { "nome": "Java", "nivel": 4 }, { "nome": "spring  boot", "nivel": 3 }, { "nome": "Docker", "nivel": 2 } ] }
```

**Como funciona o catálogo:** cada nome é normalizado (sem espaços extra, minúsculas, sem acentos).
Se já existir no catálogo uma competência com a mesma chave, é reutilizada (com o nome que já tinha);
senão, é criada com o nome como foi escrito (sem espaços extra).
Exemplo: "spring  boot" reutiliza "Spring Boot" se já existir.

**Resposta `200 OK`:** a lista final, ordenada por nome.

```json
[
  { "competenciaId": 3, "nome": "Docker", "nivel": 2 },
  { "competenciaId": 1, "nome": "Java", "nivel": 4 },
  { "competenciaId": 2, "nome": "Spring Boot", "nivel": 3 }
]
```

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `A lista de competências é obrigatória.` | Falta `competencias` |
| 400 | `O nome da competência é obrigatório.` / `O nome da competência não pode exceder 80 caracteres.` | Nome inválido |
| 400 | `O nível da competência é obrigatório.` / `O nível da competência deve estar entre 1 e 5.` | Nível inválido |
| 422 | `Pode indicar no máximo 30 competências.` | Mais de 30 |
| 422 | `A competência "Comunicação" está repetida.` | Dois nomes iguais depois de normalizados (ex.: "Comunicação" e "comunicacao") |

---

## `POST /api/estudantes/me/cv` — Enviar o CV

**Formato:** `multipart/form-data`, com um campo **`ficheiro`** (ver [como enviar no Postman](README.md#24-enviar-um-ficheiro-cv-documentos)).

| Regra | Detalhe |
|---|---|
| Tipo | Só PDF: `Content-Type: application/pdf` **e** conteúdo a começar por `%PDF-` |
| Tamanho | Máx. 5 MB |
| Substituição | Um CV novo substitui o anterior (o antigo é apagado) |

```bash
curl -X POST $API/estudantes/me/cv -H "Authorization: Bearer $TOKEN" \
  -F "ficheiro=@cv-ana.pdf;type=application/pdf"
```

**Resposta `201 Created`**

```json
{ "id": 10, "nomeOriginal": "cv-ana.pdf", "tamanhoBytes": 183442, "criadoEm": "2026-10-27T11:02:00Z", "semTexto": false }
```

`semTexto: true` quando as primeiras páginas não têm texto selecionável (ex.: CV digitalizado): o CV fica guardado, mas a compatibilidade não pode usar o seu conteúdo — o frontend avisa o estudante.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `O pedido contém dados em falta ou num formato inválido.` | Falta o campo `ficheiro` (ou tem outro nome) |
| 413 | `O ficheiro excede o limite de 5 MB.` | Ficheiro grande |
| 422 | `O ficheiro está vazio.` | Ficheiro com 0 bytes |
| 422 | `Só são aceites ficheiros PDF.` | Não é PDF (inclui imagens renomeadas para `.pdf`) |
| 422 | `O PDF está danificado ou incompleto.` | O PDF não abre (cortado, corrompido) |
| 422 | `O PDF está protegido por senha; envie uma versão sem senha.` | Senha de abertura |
| 422 | `O PDF não tem páginas.` | |

## `GET /api/estudantes/me/cv` — Descarregar o meu CV

**Resposta `200 OK`:** o PDF (`Content-Type: application/pdf`, `Content-Disposition: inline; filename="..."`).

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `O estudante ainda não enviou o CV.` | Sem CV |
| 404 | `O ficheiro não foi encontrado no armazenamento.` | Ficheiro desapareceu do disco |

## `DELETE /api/estudantes/me/cv` — Apagar o meu CV

**Resposta `204 No Content`** (sem corpo). **Erro:** 404 `O estudante ainda não enviou o CV.`

---

## `GET /api/competencias` — Autocompletar competências

**Acesso:** qualquer conta autenticada.

| Parâmetro | Tipo | Obrigatório | Efeito |
|---|---|---|---|
| `termo` | texto | não | Parte do nome. Não distingue acentos nem maiúsculas. Vazio ou omitido = primeiras 20 por nome. |

Exemplo: `GET /api/competencias?termo=spr`

**Resposta `200 OK`:** até **20** competências, por nome.

```json
[ { "id": 2, "nome": "Spring Boot" }, { "id": 9, "nome": "Spring Security" } ]
```

O catálogo cresce sozinho com as competências que os estudantes indicam e com as que as empresas escrevem nas vagas.

## `POST /api/competencias` — Acrescentar uma competência ao catálogo

**Acesso:** EMPRESA (outros papéis → 403). Usado no formulário da vaga quando a competência pedida não está no catálogo.

**Corpo:** `{ "nome": "Gestão de Redes" }` — obrigatório, até 80 caracteres (`400` com `O nome da competência é obrigatório.` ou `O nome da competência não pode exceder 80 caracteres.`).

**Resposta `200 OK`:** `{ "id": 41, "nome": "Gestão de Redes" }`. Os espaços a mais são retirados. Um nome que já existe no catálogo, sem contar maiúsculas, acentos e espaços (`"gestao  de redes"`), devolve a competência existente, sem duplicar.
