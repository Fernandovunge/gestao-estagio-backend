# Carta de estágio digital

Spec: `gestao-estagios-fd/docs/superpowers/specs/2026-12-06-carta-estagio-design.md` (opções de assinatura em `…-opcoes-assinatura.pdf`; **opção B**, provisória).

O estudante pede uma carta de apresentação («Solicitação de Estágio Académico») para uma entidade; a **Coordenação de Estágios** faz a triagem (escolhe o orientador); o **coordenador do curso** do estudante assina; o sistema emite o PDF (assinatura, carimbo, código e QR; selo PAdES se houver certificado), envia-o por email e qualquer entidade o confirma numa página pública.

Estados: `PEDIDA → PARA_ASSINATURA → EMITIDA → ANULADA`; `PEDIDA → RECUSADA`; `PARA_ASSINATURA → PEDIDA` (devolvida); `PEDIDA | PARA_ASSINATURA → CANCELADA` (estudante).

## Coordenadores de curso (papel `COORDENADOR_CURSO`)

| Método | Rota | Acesso | Notas |
|---|---|---|---|
| POST | `/api/coordenadores-curso` | INSTITUICAO | `{nomeCompleto, email, titulo?, cargo, cursoIds[]}` → 201 com a senha temporária (como os orientadores). Curso com outro coordenador ativo → 409 `O curso <nome> já tem coordenador.`; curso de outra instituição → 404 |
| GET | `/api/coordenadores-curso` | INSTITUICAO | Lista: título, nome, cargo, cursos, ativo, `temAssinatura` |
| PUT | `/api/coordenadores-curso/{id}` | INSTITUICAO | `{titulo?, cargo, cursoIds[]}` |
| PATCH | `/api/coordenadores-curso/{id}/ativar` · `/desativar` | INSTITUICAO | Reativar com um curso entretanto atribuído a outro → 409. Desativado deixa de assinar e de consultar logo no pedido seguinte (o token ainda válido dá 403) |
| GET | `/api/coordenador-curso/me` | COORDENADOR_CURSO | O próprio, com os cursos |
| GET | `/api/coordenador-curso/carimbo` | COORDENADOR_CURSO | O carimbo da instituição (PNG), para a pré-visualização na página «A minha assinatura»; 404 `A coordenação ainda não carregou o carimbo.` |
| PUT / GET | `/api/coordenador-curso/assinatura` | COORDENADOR_CURSO | Multipart `ficheiro`: PNG até 1 MB (outro formato → 422 `A assinatura tem de ser uma imagem PNG.`; maior → 413) |

Um coordenador pode ter vários cursos; um curso tem no máximo um coordenador **ativo**.

## Configuração da carta (INSTITUICAO)

| Método | Rota | Notas |
|---|---|---|
| GET / PUT | `/api/cartas/configuracao` | `{texto}`; parágrafos separados por uma linha em branco; campos `{curso}`, `{estudante}`, `{numero_estudante}`, `{duracao_horas}` (80), `{orientador}`, `{email_orientador}`, `{entidade}`, `{destinatario}`, `{instituicao}` ("nome (sigla)"). Campo desconhecido → 400 com a lista dos válidos. Sem texto gravado vale o do modelo do INSUTEC, neutro quanto ao género. A resposta traz ainda `campos`, `temCarimbo`, `textoInicial` (o do modelo, para «Repor o texto original») e `instituicao` ("nome (sigla)") |
| PUT | `/api/cartas/configuracao/carimbo` | PNG até 1 MB |
| GET | `/api/cartas/configuracao/carimbo` | O PNG carregado, para a folha do modelo no ecrã; 404 `Ainda não carregou o carimbo.` |
| DELETE | `/api/cartas/configuracao/carimbo` | Tira o carimbo e apaga a imagem; as cartas emitidas a seguir saem sem carimbo (as já emitidas não mudam). Sem carimbo, não faz nada. |

O logótipo do cabeçalho da carta é o da instituição ([api/instituicao.md](instituicao.md#logótipo)); desde 2026-12-29 já não se carrega aqui. Sem logótipo, o cabeçalho usa o nome da instituição.
| GET | `/api/cartas/configuracao/pre-visualizacao` | PDF com dados de exemplo |

## Pedidos

| Método | Rota | Acesso | Notas |
|---|---|---|---|
| POST | `/api/cartas` | ESTUDANTE | `{entidade, destinatario, nota?}` → 201. 422, pela ordem: `Defina o seu curso no perfil antes de pedir uma carta.` · `Já tem um estágio em curso ou em preparação.` · `A sua documentação não permite pedir a carta: …` · `Não há ano letivo ativo.` · `Atingiu o limite de 5 pedidos de carta em curso.` · `Já tem um pedido de carta para esta entidade.` (compara só letras e algarismos, sem acentos) |
| GET | `/api/cartas/minhas` | ESTUDANTE | |
| POST | `/api/cartas/{id}/cancelar` | ESTUDANTE | Só PEDIDA ou PARA_ASSINATURA |
| GET | `/api/cartas?estado=` | INSTITUICAO | Paginado, da instituição |
| POST | `/api/cartas/{id}/triar` | INSTITUICAO | `{orientadorId}` (ativo, da instituição; senão 404). Curso sem coordenador ativo com assinatura → 422 |
| POST | `/api/cartas/{id}/recusar` · `/anular` | INSTITUICAO | `{motivo}` obrigatório. Anular só EMITIDA |
| GET | `/api/cartas/para-assinar` · `/assinadas` | COORDENADOR_CURSO | Só dos seus cursos |
| GET | `/api/cartas/{id}/pre-visualizacao` | COORDENADOR_CURSO | A carta sem número nem código |
| POST | `/api/cartas/{id}/assinar` | COORDENADOR_CURSO | Sem assinatura carregada → 422 `Carregue a sua assinatura antes de assinar.`; carta de outro curso → 404 |
| POST | `/api/cartas/{id}/devolver` | COORDENADOR_CURSO | `{motivo}`; volta a PEDIDA |
| GET | `/api/cartas/{id}/pdf` | ESTUDANTE (o próprio), INSTITUICAO, COORDENADOR_CURSO (do curso) | O PDF guardado, `Carta_de_Estagio_<Entidade>_<numero>.pdf`; antes de emitida → 422 |

**Emissão:** número `CE-<ano>-<0001>` (sequência por ano), código de verificação aleatório `XXXX-XXXX-XXXX` (sem 0/O/1/I), validade até ao fim do ano letivo ativo, cópias do estudante, curso e signatário (a verificação não muda se o perfil mudar). O PDF fica guardado.

**Selo PAdES:** com `CARTAS_CERTIFICADO_CAMINHO` (PKCS#12) e `CARTAS_CERTIFICADO_SENHA` (ou `app.cartas.certificado.*`) o PDF é assinado (CAdES destacado, BouncyCastle); sem eles, não.

**Avisos:** `CARTA_PEDIDA` e `CARTA_DEVOLVIDA` (à coordenação), `CARTA_PARA_ASSINAR` (ao coordenador, com email), `CARTA_EM_ASSINATURA`, `CARTA_RECUSADA`, `CARTA_EMITIDA` (email com a carta em anexo) e `CARTA_ANULADA` (ao estudante).

## Verificação pública

`GET /api/publico/cartas/{codigo}` — **sem login**. Aceita minúsculas, espaços e sem hífenes. Responde `{numero, estado: VALIDA|ANULADA|EXPIRADA, entidade, destinatario, estudante, curso, emitidaEm, validaAte, signatario: {titulo, nome, cargo}}` e nada mais. Inexistente → 404 `Carta não encontrada.`

## Consulta do coordenador de curso (só leitura)

`GET /api/coordenador-curso/estudantes?termo=` e `/{id}`, `/{id}/perfil`, `/{id}/cv`, `/{id}/documentos`, `/{id}/documentos/{documentoId}/ficheiro`, `/{id}/estagios`, `/{id}/candidaturas`, `/{id}/cartas` — só estudantes dos seus cursos (outro → 404). As páginas do estágio e da avaliação (`/api/estagios/{id}/…`, `/api/estagios/{id}/avaliacao`, ficha da empresa) aceitam-no para os estágios dos seus cursos (`AcessoEstagio.podeLer`). Qualquer escrita deste papel → 403.

## Como testar

`bash scripts/e2e-cartas.sh` (28 passos, base temporária, porta 8089, email desligado).
