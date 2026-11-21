# Estágio externo — `/api/estagios-externos/pedidos`

[← Guia da API](README.md)

Para o estudante que conseguiu estágio numa empresa que **não está no sistema** (por exemplo, por indicação de um familiar). Não passa pelas candidaturas: envia o comprovativo da empresa, a coordenação aprova e escolhe o orientador, e o **orientador faz o papel da empresa** no acompanhamento e na avaliação. Fluxo em [4. Fluxos](../04-fluxos.md#466-estágio-externo).

## Estudante

| Verbo | Rota | Para quê |
|---|---|---|
| POST | `/api/estagios-externos/pedidos` | Multipart: `dados` (JSON) + `comprovativo` (PDF, até 5 MB) → **201** |
| GET | `/api/estagios-externos/pedidos/meus` | Os seus pedidos, o mais recente primeiro |
| GET | `/api/estagios-externos/pedidos/meus/{id}/comprovativo` | O PDF que enviou (o de outro estudante: **404**) |
| PATCH | `/api/estagios-externos/pedidos/{id}/cancelar` | Só enquanto `PENDENTE` |

```json
{
  "empresaNome": "Família & Filhos, Lda", "empresaNif": "5000 123 456", "empresaContacto": "rh@familia.ao",
  "empresaLocalidade": "Luanda", "empresaSetor": "Comércio", "empresaTipo": "PRIVADA",
  "responsavelNome": "Maria Lopes", "responsavelCargo": "Diretora",
  "horario": { "dataInicio": "2027-02-01", "dataFim": "2027-04-30", "diasTrabalho": ["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY"],
               "horaEntrada": "09:00", "horaSaida": "17:00", "pausaMinutos": 60, "modalidade": "PRESENCIAL",
               "local": { "latitude": -8.81, "longitude": 13.23, "raioMetros": 300 } }
}
```

O `empresaContacto` tem de ser um email (guardado em minúsculas) ou um telefone até 30 caracteres: **422** `Indique um email ou um telefone (até 30 caracteres) da empresa.` O `horario` é o que a **empresa definiu**; segue as mesmas regras da preparação de um estágio (4–60 h semanais, mínimo de 80 h, local obrigatório em presencial e híbrido). O NIF guarda-se sem espaços e em maiúsculas e segue o formato do registo das empresas (10 dígitos, ou o formato do BI): **422** `NIF inválido. Utilize 10 dígitos para uma empresa ou o formato de BI aplicável ao empresário em nome individual.` Dois pedidos enviados ao mesmo tempo: o segundo recebe **422** `Já tem um pedido por decidir.`

**Enquanto houver um pedido `PENDENTE` ou `APROVADO`** (com o estágio ainda por terminar: nem interrompido nem concluído), o estudante não vê vagas nem se candidata: `GET /api/vagas…`, `/api/vagas/recomendadas` e `POST /api/vagas/{id}/candidaturas` respondem **422** `Tem um estágio externo em curso ou por aprovar.`; `GET /api/me` traz `"estagioExterno": { "estado": "PENDENTE" }`.

| Código | Mensagem |
|---|---|
| 422 | `Já tem um estágio.` · `Já tem um pedido por decidir.` · `Só pode cancelar um pedido por decidir.` · as mensagens do horário (ex.: `O estágio prevê 56 horas; o mínimo é 80.`) |

## Coordenação (INSTITUICAO, ADMIN)

| Verbo | Rota | Para quê |
|---|---|---|
| GET | `/api/estagios-externos/pedidos?estado=PENDENTE&page=&size=` | Fila, os mais antigos primeiro |
| GET | `/api/estagios-externos/pedidos/{id}` · `/{id}/comprovativo` | Detalhe e PDF |
| POST | `/api/estagios-externos/pedidos/{id}/aprovar` | `{ "orientadorId": 12 }` |
| POST | `/api/estagios-externos/pedidos/{id}/rejeitar` | `{ "motivo": "…" }` (10–500) |

Cada pedido traz `pedido` (os dados acima, `estado`, `motivoRejeicao`, `estagioId`), o estudante (`estudanteNome`, `numeroEstudante`, `cursoNome`) e **`avisoNif`** quando o NIF já é de uma empresa registada (a aprovação liga o estágio a essa empresa): `Esta empresa já está registada no sistema (Nome).` (aprovada), `…(Nome), com o registo por aprovar.` ou `…(Nome), com o registo rejeitado.`

**Aprovar:**
1. Reutiliza a empresa com esse NIF ou cria uma `EXTERNA` (sem conta; não aparece na lista de parceiras nem no painel).
2. Cria o estágio com `externo: true`, sem vaga nem candidatura, com o orientador e o horário do pedido, em `EM_PREPARACAO`.
3. Retira as candidaturas ativas do estudante (`Retirada: o estudante tem um estágio externo.`).

Erros: **422** `O pedido já foi decidido.` · `O estudante já tem um estágio.` · `O orientador tem de ser um orientador ativo da instituição do estudante.`

A conta de uma empresa (mesmo parceira, com o mesmo NIF) **não tem acesso** a um estágio externo. Se a empresa externa se registar mais tarde pelo registo público (com o mesmo NIF), o registo aproveita-a e ela passa a `PENDENTE`, à espera da aprovação como as outras.

Com um pedido pendente ou aprovado, o estudante também não aceita ofertas: `POST /api/candidaturas/{id}/confirmar` dá **422** `Tem um estágio externo em curso ou por aprovar.`

## No estágio (orientador)

| Verbo | Rota | Para quê |
|---|---|---|
| PATCH | `/api/estagios/{id}/confirmar-horario` | Confirma o horário da empresa (corpo opcional: um `horario` corrigido). Sem isto, o estágio não começa (`Falta o orientador confirmar o horário.`) |
| PATCH | `/api/estagios/{id}/acompanhamento` | `{ "dias": ["MONDAY"], "inicio": "17:00", "fim": "18:00" }` — os seus horários de acompanhamento |

O acompanhamento **não pode coincidir** com o horário na empresa: **422** `O acompanhamento não pode coincidir com o horário na empresa.` Tocar só na fronteira (empresa até às 17:00, acompanhamento a partir das 17:00) é aceite. Cada alteração fica no histórico do estágio (`ACOMPANHAMENTO_DEFINIDO`); um dia vazio na lista dá **400** `Os dias de acompanhamento não podem estar vazios.`

No estágio externo, o orientador usa as rotas que o supervisor usaria: validar, devolver e marcar falta nos registos, validar ou rejeitar as atividades do plano (que é ele quem escreve), dias especiais, alterar o horário (sem chocar com o acompanhamento), mudar a data de fim (`PATCH /api/estagios/{id}/data-fim`) e preencher a ficha oficial. Vê também o local do estágio. Num estágio normal essas rotas continuam só do supervisor (o orientador recebe **404**).

**Ficha oficial:** o estudante envia a ficha assinada e carimbada pela empresa, `POST /api/estagios/{id}/avaliacao/ficha/ficheiro` (multipart `ficheiro`, PDF). O orientador transcreve as 8 notas e submete; sem o PDF: **422** `Envie primeiro a ficha assinada pela empresa.` Depois de submetida, o PDF já não se troca. Ver [avaliacoes.md](avaliacoes.md).

## Estágio já concluído (2026-11-21)

O INSUTEC aceita que um estudante que **já fez** o estágio numa empresa não parceira entregue só o relatório avaliativo. Não há acompanhamento: o estudante informa a empresa, as datas e as horas e envia a declaração e o relatório final, **com a ficha oficial da empresa (assinada e carimbada) anexada** (o modelo está nos [documentos de apoio](documentos-apoio.md)). A nota sai do relatório, como nos outros estágios.

**Pedido:** a mesma rota `POST /api/estagios-externos/pedidos`, com `"concluido": true` em `dados` e **sem** `horario`:

```json
{ "empresaNome": "Família & Filhos, Lda", "empresaNif": "5000 123 456", "empresaContacto": "rh@familia.ao",
  "empresaLocalidade": "Luanda", "empresaSetor": "Comércio", "empresaTipo": "PRIVADA",
  "concluido": true, "dataInicio": "2026-07-01", "dataFim": "2026-10-31", "horasTotais": 120 }
```

Partes multipart: `comprovativo` (PDF, até 5 MB) e **`relatorio`** (PDF, até 10 MB).

| Código | Mensagem |
|---|---|
| 422 | `Num estágio já concluído não se indica o horário.` · `Indique as datas de início e de fim.` |
| 422 | `A data de fim tem de ser anterior a hoje.` · `A data de início tem de ser anterior à data de fim.` |
| 422 | `Só são aceites estágios terminados no ano letivo atual ou no anterior.` (a data de fim tem de ser a partir do início do ano letivo anterior ao ativo — o mais recente que acaba antes de o ativo começar —, ou do ativo se não houver) · `Não há um ano letivo ativo.` |
| 422 | `Indique as horas totais do estágio.` · `O estágio tem 72,5 horas; o mínimo é 80.` · `As horas totais não cabem no período indicado (no máximo 60 horas).` (12 h por dia do período, as duas datas incluídas) · `Envie o relatório final.` |
| 422 | Num pedido normal, `horasTotais`, datas soltas ou `relatorio`: `Estes dados só se indicam num estágio já concluído.` Sem `horario`: `Indique as datas e o horário do estágio.` |

A resposta traz `concluido`, `horasTotais` e `relatorio` (os campos do horário vêm a `null`). O PDF do relatório abre-se em `GET …/pedidos/meus/{id}/relatorio` (estudante) e `GET …/pedidos/{id}/relatorio` (coordenação, que confirma que traz a ficha e as horas).

**Aprovar** (`{ "orientadorId": … }`, como os outros):
1. Empresa pelo NIF ou `EXTERNA`, como hoje.
2. Estágio `externo` com **`semAcompanhamento: true`**, já **`CONCLUIDO`**, com as datas do pedido e `horasDeclaradas`, sem horário. `confirmadoEm` é o dia seguinte à data de fim (00:00 de Luanda): as estatísticas contam-no no ano em que terminou.
3. A avaliação nasce aberta e o relatório do pedido fica como **relatório final** (no prazo).
4. O orientador recebe `EXTERNO_PARA_AVALIAR` (★): `Tem um relatório de estágio externo para avaliar: Nome (Empresa).`

Num estágio sem acompanhamento, o diário, as atividades e as tarefas recusam escrita: **422** `Este estágio foi registado depois de terminar; não tem acompanhamento.` A avaliação segue em [avaliacoes.md](avaliacoes.md#estágio-sem-acompanhamento).
