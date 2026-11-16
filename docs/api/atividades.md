# Plano de atividades

Desde 2026-11-15, as atividades do estagiário vêm do **plano de atividades da empresa**. Este plano **substitui as tarefas do supervisor**: as rotas `/api/tarefas/**` já não existem.

Neste fluxo:
- A **empresa** define o plano. Num estágio externo, quem o define é o **orientador**.
- O **estagiário** entrega cada atividade até ao prazo. Depois de submetida, a entrega **não se altera**.
- O **supervisor** valida ou rejeita a entrega. Num estágio externo, é o **orientador** que decide.

Spec: `gestao-estagios-fd/docs/superpowers/specs/2026-11-15-plano-atividades-design.md`.

## Quem faz o quê

| Perfil | Pode |
|---|---|
| EMPRESA | Gerir os seus modelos de plano. Aplicar um modelo na preparação. Gravar o plano de cada estágio seu |
| ORIENTADOR | Gravar o plano de um estágio **externo** (sem modelos). Decidir e dar novo prazo nos externos. Ler o plano dos outros estágios que orienta |
| ESTUDANTE | Ver o plano, entregar as atividades por submeter e abrir os anexos |
| SUPERVISOR | Ver o plano. Validar, rejeitar e dar novo prazo. Ver a fila "Atividades por validar" |
| INSTITUICAO · ADMIN | Só leitura |

Fora do alcance de quem pede, a resposta é **404**.

## Estados

| Estado | Quando |
|---|---|
| `POR_SUBMETER` | Criada, ou depois de um novo prazo |
| `SUBMETIDA` | O estagiário entregou. A entrega fica fechada |
| `VALIDADA` · `REJEITADA` | O supervisor decidiu. Rejeitar exige comentário |
| `NAO_ENTREGUE` | O prazo passou sem entrega (tarefa automática de hora a hora) |
| `CANCELADA` | A empresa retirou-a depois do início, com motivo |

O **prazo** termina às **23:59 do dia do prazo, hora de Luanda**.

---

## Modelos da empresa — `/api/planos-modelo` (EMPRESA)

| Verbo | Rota | Faz |
|---|---|---|
| GET | `/api/planos-modelo?ativo=` | Os modelos da empresa (todos, ou só ativos/inativos), por nome |
| GET | `/api/planos-modelo/{id}` | Um modelo |
| POST | `/api/planos-modelo` | Cria (**201**) |
| PUT | `/api/planos-modelo/{id}` | Substitui o nome, a descrição e as atividades |
| POST | `/api/planos-modelo/{id}/desativar` · `/ativar` | Desativa ou reativa |

```json
{ "nome": "Desenvolvimento web — 8 semanas", "descricao": "Plano base.",
  "atividades": [ { "titulo": "Ambiente e repositório", "descricao": "…", "diaPrazo": 1 },
                  { "titulo": "Ecrã de login", "diaPrazo": 5 } ] }
```

**Regras:**
- O nome tem 3 a 120 caracteres, sem contar os espaços à volta (o mesmo para os títulos: 3 a 150). Um item nulo na lista dá 400.
- Há de 1 a 50 atividades. Cada título tem 3 a 150 caracteres e o `diaPrazo` vai de 1 a 366, contado a partir do início (dia 1 = data de início do estágio).
- A ordem das atividades é a da lista.
- Editar um modelo **não toca** nos estágios onde já foi aplicado.

**Erros:**
- 409 `Já existe um modelo ativo com este nome.` A comparação ignora maiúsculas e minúsculas, e o erro também acontece ao reativar.
- 404 `Modelo não encontrado.` quando o modelo é de outra empresa.

## Plano de um estágio

| Verbo | Rota | Acesso |
|---|---|---|
| GET | `/api/estagios/{id}/atividades` | Quem vê o estágio |
| PUT | `/api/estagios/{id}/atividades` | EMPRESA; ORIENTADOR num externo |
| POST | `/api/estagios/{id}/atividades/aplicar-modelo` | EMPRESA, `{ "modeloId": 3 }` |

A resposta é a lista das atividades, ordenada por prazo:

```json
[ { "id": 7, "ordem": 1, "titulo": "Ecrã de login", "descricao": "…", "prazo": "2027-02-13",
    "estado": "SUBMETIDA", "submetidaEm": "…", "decisao": null, "comentario": null,
    "submissoes": 1, "motivoCancelamento": null } ]
```

Os campos `submetidaEm`, `decisao` e `comentario` dizem respeito à **última** entrega.

**Aplicar um modelo:**
- Só na preparação e com as datas definidas.
- Substitui o plano. Cada prazo é `dataInicio + diaPrazo − 1`. Um prazo que passe da data de fim fica como está e conta como pendência, para a empresa o ajustar.
- **Erros:**
  - 422 `Só é possível aplicar um modelo na preparação.`
  - 422 `Defina as datas de início e fim antes de aplicar um modelo.`
  - 422 `O modelo não está ativo.`

**Gravar o plano** (`PUT`) envia o plano completo: `{ "atividades": [ { "id": 7, "titulo": "…", "descricao": "…", "prazo": "…" }, { "titulo": "Nova", "prazo": "…" } ], "motivo": "…" }`. As atividades existentes vão com `id`; as novas vão sem ele.

- **Na preparação:** tudo é livre, e as atividades que faltam na lista são apagadas.
- **Em curso:**
  - Só se mudam as atividades `POR_SUBMETER`, e um prazo novo tem de ser hoje ou depois.
  - Uma atividade por submeter que falte na lista passa a `CANCELADA`, com o `motivo`.
  - As canceladas não precisam de vir na lista.
- Os prazos novos ou mudados têm de ficar dentro das datas do estágio.
- **Erros:**
  - 422 `O prazo está fora do período do estágio.`
  - 422 `O prazo deve ser hoje ou depois.`
  - 422 `Só é possível alterar atividades por submeter.`
  - 422 `Indique o motivo para cancelar atividades.`
  - 422 `Atividade não encontrada neste plano.`
  - 422 `Defina as datas de início e fim antes de definir o plano.`
  - 422 `O estágio já terminou.` quando o estágio está concluído ou interrompido.
- O estagiário recebe **um** aviso `PLANO_ALTERADO` por gravação, e só se alguma coisa mudou.

**Pendência:** a preparação mostra `Falta o plano de atividades.` e o estágio **não começa** em três casos: não há atividades não canceladas; algum prazo está fora das datas; ou alguma atividade por submeter tem o prazo antes de hoje. Este último caso evita que um estágio que arranca atrasado comece com atividades logo "não entregues". Mudar as datas não altera os prazos: um prazo que fique fora volta a contar como pendência.

## Entrega do estagiário

`POST /api/atividades/{id}/submeter` (ESTUDANTE, `multipart/form-data`):
- `descricao`: de 20 a 4000 caracteres.
- `anexos`: até 3 ficheiros, opcionais. Cada um é PDF, PNG ou JPEG, até 10 MB, e o tipo é decidido pelos primeiros bytes. O pedido inteiro pode ter até 31 MB.

Responde **200** com o detalhe:

```json
{ "atividade": { … },
  "estudante": { "id": 10, "nome": "Ana Silva" },
  "submissoes": [ { "numero": 1, "descricao": "…", "submetidaEm": "…",
                    "anexos": [ { "ficheiroId": 31, "nome": "prova.pdf", "tipo": "application/pdf", "tamanho": 20480 } ],
                    "decisao": "REJEITADA", "comentario": "…", "decididaPor": { "id": 20, "nome": "…" }, "decididaEm": "…" } ],
  "historico": [ { "evento": "CRIADA", "autor": { … }, "detalhe": null, "criadoEm": "…" } ] }
```

| Código | Mensagem |
|---|---|
| 400 | `A descrição deve ter entre 20 e 4000 caracteres.` · `No máximo 3 anexos.` |
| 422 | `O anexo deve ser PDF, PNG ou JPEG.` |
| 422 | `O estágio não está em curso.` (num estágio concluído, só se aceita se o prazo ainda não passou) |
| 422 | `Só é possível submeter atividades por submeter.` |
| 422 | `O prazo para submeter esta atividade terminou.` |
| 404 | `Atividade não encontrada.` (de outro estudante) |

Não há rota para alterar uma entrega: `PUT /api/atividades/{id}` dá **405**.

| Verbo | Rota | Acesso |
|---|---|---|
| GET | `/api/atividades/{id}` | Quem vê o estágio (detalhe com as entregas e o histórico) |
| GET | `/api/atividades/anexos/{ficheiroId}` | Quem vê a atividade. O PDF abre no browser e as imagens descarregam-se. Caso contrário, 404 `Anexo não encontrado.` |

## Decisão do supervisor

| Verbo | Rota | Corpo |
|---|---|---|
| POST | `/api/atividades/{id}/validar` | `{ "comentario": "…" }`, opcional (até 1000) |
| POST | `/api/atividades/{id}/rejeitar` | `{ "comentario": "…5 a 1000…" }`. Sem ele: 400 `Indique o motivo da rejeição.` |
| POST | `/api/atividades/{id}/novo-prazo` | `{ "prazo": "2027-02-20", "motivo": "…5 a 1000…" }` |
| GET | `/api/atividades/por-validar` | — |

**Validar e rejeitar:**
- Só se aplicam a uma atividade `SUBMETIDA`; caso contrário dá 422 `Só é possível decidir atividades submetidas.`
- Continuam possíveis depois de o estágio terminar.
- Num estágio interrompido dão 422 `O estágio foi interrompido.`

**Novo prazo:**
- Só numa atividade `NAO_ENTREGUE` ou `REJEITADA`; caso contrário dá 422 `Só é possível dar novo prazo a atividades não entregues ou rejeitadas.`
- O prazo tem de ser hoje ou depois; caso contrário dá 422 `O prazo deve ser hoje ou depois.`
- A atividade volta a `POR_SUBMETER`. A entrega anterior fica, com a decisão que teve, e a seguinte é a n.º 2.

**Fila "Atividades por validar":**
- Mostra as atividades `SUBMETIDA` dos estágios em que quem pede é o supervisor atual. Para o orientador, só as dos externos.
- Vêm da mais antiga para a mais recente:

```json
[ { "atividadeId": 7, "estagioId": 3, "estudante": { "id": 10, "nome": "Ana Silva" }, "numeroEstudante": "INF2026A01",
    "titulo": "Ecrã de login", "descricaoPlano": "…", "prazo": "2027-02-13", "submetidaEm": "…", "anexos": 1 } ]
```

## Prazos automáticos

A tarefa de hora a hora (`app.estagios.transicoes-cron`), depois das transições do estágio, faz duas coisas:
- **Não entregue:** as atividades `POR_SUBMETER` com o prazo já passado, em estágios em curso ou concluídos, passam a `NAO_ENTREGUE` e geram o aviso `ATIVIDADE_NAO_ENTREGUE`.
- **Lembrete:** as atividades `POR_SUBMETER` de estágios em curso cujo prazo termina nos próximos 2 dias geram o aviso `ATIVIDADE_PRAZO`, uma só vez. Um novo prazo volta a permitir o lembrete.

Nas duas, correr outra vez no mesmo dia não repete nada. Cada atividade é tratada na sua transação: um conflito (por exemplo, a empresa a editar a mesma atividade) fica no log e essa atividade fica para a hora seguinte, sem desfazer as outras nem travar as transições do estágio.

## No resumo e na avaliação

- `GET /api/estagios/{id}/resumo` traz `atividades`:
  - `total`: as atividades não canceladas;
  - `validadas`, `rejeitadas`, `naoEntregues`, `porSubmeter` e `submetidas`;
  - `percentagemCumprida`: validadas ÷ (atividades com prazo já passado ou já decididas); vem `null` sem base.
- A ficha da empresa (`/avaliacao/ficha`) traz os mesmos números em `atividades`, como **prova**. Não entram na nota.
- O painel de acompanhamento traz `atividadesPorValidar` (submetidas por verificar; para o orientador só nos externos) e marca `motivoRisco: "ATIVIDADES"` quando há 2 ou mais atividades não entregues ou rejeitadas. Esta verificação só se faz depois das horas e da assiduidade.

## Teste de ponta a ponta

`bash scripts/e2e-plano.sh` percorre:
1. O modelo e a pendência.
2. Aplicar o modelo e o início do estágio.
3. A entrega com anexo e a entrega fechada.
4. Rejeitar, novo prazo e a segunda entrega validada.
5. O prazo falhado.
6. A alteração do plano depois do início e as rotas das tarefas, que já não existem.
