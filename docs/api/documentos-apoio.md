# Documentos de apoio — `/api/documentos-apoio`

[← Guia da API](README.md)

A coordenação publica documentos úteis (regulamento da cadeira de estágios, modelo do relatório, ficha oficial de avaliação, …) e escolhe a quem se destinam: **estudantes**, **orientadores** e/ou **supervisores**. Cada pessoa só vê e descarrega os que lhe são destinados.

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/documentos-apoio` | INSTITUICAO, ADMIN | Todos, incluindo os retirados |
| POST | `/api/documentos-apoio` | INSTITUICAO, ADMIN | Publicar. Multipart: `dados` (JSON) + `ficheiro` |
| PUT | `/api/documentos-apoio/{id}` | INSTITUICAO, ADMIN | Editar título, descrição e destinatários (JSON) |
| POST | `/api/documentos-apoio/{id}/ficheiro` | INSTITUICAO, ADMIN | Substituir o ficheiro (multipart `ficheiro`) |
| PATCH | `/api/documentos-apoio/{id}/retirar` · `/repor` | INSTITUICAO, ADMIN | Deixar de mostrar / voltar a mostrar |
| GET | `/api/documentos-apoio/para-mim` | ESTUDANTE, ORIENTADOR, SUPERVISOR | Os ativos destinados ao papel de quem pede |
| GET | `/api/documentos-apoio/{id}/ficheiro` | Coordenação, ou destinatário | PDF abre no browser; Word descarrega |

**`dados`** (POST e PUT):

```json
{ "titulo": "Regulamento da cadeira de estágios", "descricao": "Versão de 2021.",
  "paraEstudantes": true, "paraOrientadores": true, "paraSupervisores": false }
```

Os destinatários omitidos contam como `false`. Resposta: os mesmos campos, `id`, `ativo`, `ficheiro` (`id`, `nomeOriginal`, `tamanhoBytes`, `criadoEm`), `tipoConteudo`, `publicadoPor`, `criadoEm`, `atualizadoEm`.

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `Escolha pelo menos um destinatário.` | Nenhum destinatário |
| 422 | `Só são aceites ficheiros PDF ou Word (.docx).` | Outro formato, `.doc` antigo, ou conteúdo que não bate com o tipo (ex.: PDF renomeado para `.docx`) |
| 422 | `O PDF está danificado ou incompleto.` | O PDF não abre (cortado, corrompido) |
| 422 | `O PDF está protegido por senha; envie uma versão sem senha.` | Senha de abertura |
| 422 | `O PDF não tem páginas.` | |
| 413 | `O ficheiro excede o limite de 10 MB.` | Acima de 10 MB |
| 404 | `Documento não encontrado.` | Retirado, ou não destinado a quem pede, ou de outra instituição |

O `.docx` é verificado pelo conteúdo: tem de ser um ZIP com `word/document.xml`. Se o browser enviar um tipo genérico (`application/octet-stream` ou nenhum), decide-se só pelo conteúdo (assinatura `%PDF-` ou o ZIP do Word).
