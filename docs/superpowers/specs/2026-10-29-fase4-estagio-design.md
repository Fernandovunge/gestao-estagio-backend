# Fase 4 — Estágio e acompanhamento

**Data:** 2026-10-29 · **Estado:** proposto (partes 1, 2 e 3 aprovadas em conversa)

## Objetivo

Transformar uma candidatura **confirmada** num **estágio** acompanhado do princípio ao fim:

- a **empresa** prepara o estágio (supervisor, datas, horário);
- a **coordenação** atribui o orientador;
- o **estudante** regista o trabalho de cada dia;
- o **supervisor** valida os registos e dá tarefas;
- o **orientador** acompanha e deixa observações.

O estágio começa e termina sozinho e produz os **indicadores** que a Fase 5 vai usar para a nota base.

## Fora do âmbito

- **Nota e avaliação:** ficam para a Fase 5. Aqui só se calculam e mostram os indicadores.
- **Notificações e email:** ficam para a Fase 6.
- **Relatórios finais e documentos do estágio:** ficam para a Fase 5.
- **Mais de um estágio em simultâneo para o mesmo estudante:** não é permitido.

## 1. Estágio: estados e transições

O estágio é criado **automaticamente**, na mesma transação, quando o estudante confirma a oferta (`CandidaturaService.confirmar`). Há um estágio por candidatura.

| Estado | Como se chega |
|---|---|
| `EM_PREPARACAO` | Criado com a confirmação. Orientador, supervisor, datas e horário ficam vazios. |
| `EM_CURSO` | Automático. Passa quando hoje ≥ data de início **e** não há pendências. Grava `inicioEfetivo` = hoje. |
| `CONCLUIDO` | Automático, no dia seguinte à data de fim. |
| `INTERROMPIDO` | Pela coordenação, com motivo. Pode ser por iniciativa própria ou ao aceitar um pedido de interrupção. Possível a partir de `EM_PREPARACAO` ou `EM_CURSO`. |

`CONCLUIDO` e `INTERROMPIDO` são estados finais.

**Pendências.** Calculam-se na altura e são mostradas como lista de textos. Enquanto houver alguma, o estágio não começa.

- "Falta o supervisor."
- "Falta o orientador."
- "Faltam as datas de início e fim."
- "Faltam as horas semanais e os dias de trabalho."
- "Documentos por validar: X, Y". Usa a `SituacaoDocumental` da Fase 1 (`documentosValidados`).

**Atrasado.** Um estágio está atrasado quando está em `EM_PREPARACAO`, hoje é depois da data de início e ainda há pendências. Não é um estado: é calculado e serve de filtro. Os dias antes do `inicioEfetivo` nunca contam como faltas.

**Regra da Fase 2 alterada.** Hoje, ter uma candidatura `CONFIRMADA` impede o estudante de se candidatar e de receber recomendações.
- Passa a impedir só quem tem um estágio **não interrompido**.
- Depois de uma interrupção, a candidatura continua `CONFIRMADA`, porque é história, mas o estudante pode voltar a candidatar-se.
- Afeta `CandidaturaService.candidatar` e `RecomendacaoService.recomendadas` (`JA_CONFIRMOU`).
- A contagem de lugares preenchidos da vaga **não** muda: o lugar continua ocupado.

## 2. Preparação e alterações

**A empresa prepara** com `PUT /preparacao`, só em `EM_PREPARACAO`. Pode repetir quantas vezes quiser.

| Campo | Regras |
|---|---|
| `supervisorId` | Supervisor **ativo** da própria empresa |
| `dataInicio`, `dataFim` | `dataFim` > `dataInicio`; duração máxima de 12 meses; `dataInicio` ≥ data de confirmação da candidatura |
| `horasSemanais` | Inteiro de 4 a 40 |
| `diasTrabalho` | Lista de dias da semana (`MONDAY` … `SUNDAY`), pelo menos 1, sem repetidos |

**A coordenação atribui o orientador.** Tem de ser um orientador ativo da instituição do estudante. Pode trocá-lo em `EM_PREPARACAO` ou `EM_CURSO`.

**Durante o estágio** (`EM_CURSO`), a empresa pode:
- trocar o supervisor (tem de cumprir as mesmas regras);
- mudar a data de fim, que tem de ser ≥ hoje e > início, com o mesmo máximo de 12 meses.

As outras alterações (data de início, horário) só se fazem em preparação.

**Histórico.** Cada criação, preparação, troca, mudança de data, início, conclusão, pedido de interrupção, resposta e interrupção fica numa linha. Cada linha guarda o tipo de evento, quem o fez, quando e um texto curto (o valor anterior e o novo, ou o motivo).

**Pedido de interrupção.**
- O **estudante** ou a **empresa** pedem, com um motivo de 10 a 1000 caracteres, enquanto o estágio está em `EM_PREPARACAO` ou `EM_CURSO`.
- Só pode haver **um pedido aberto** por estágio. Um segundo pedido dá 409.
- A **coordenação** responde:
  - **aceita**, e o estágio fica `INTERROMPIDO` com esse motivo;
  - **recusa**, com uma resposta obrigatória.
- Se a coordenação interromper diretamente, um pedido aberto fica marcado como aceite.

## 3. Registo diário (estudante)

**Um registo por data**, com estes campos:
- `atividades`: de 10 a 2000 caracteres;
- `horas`: de 0,5 a 12, em meias horas;
- `tarefaIds`: opcional; só tarefas `ABERTA` deste estágio, ou a própria tarefa ligada antes.

**Datas aceites:**
- **Janela:** entre `inicioEfetivo` e `dataFim`.
- **Futuro:** não se aceitam datas depois de hoje.
- **Prazo:** até **3 dias** depois da data (`app.estagios.prazo-registo-dias`). Por exemplo, o dia 10 regista-se até ao fim do dia 13, hora de Luanda.
- **Fora dos dias de trabalho:** aceite, e conta como horas extra.
- **Dias especiais:** num `FERIADO_DISPENSA` ou `FALTA_JUSTIFICADA` não se aceita registo. Para registar, o supervisor apaga primeiro a marcação.

**Estados do estágio:**
- Só se cria um registo com o estágio `EM_CURSO`.
- Depois de `CONCLUIDO` continuam a aceitar-se registos dos últimos dias, até ao fim do prazo de cada um. Isto ajusta a parte 1: sem o ajuste, os últimos 3 dias nunca se poderiam registar.
- `INTERROMPIDO` não aceita mais registos.

**Estados do registo:**

| Estado | Quem muda | O estudante pode editar |
|---|---|---|
| `SUBMETIDO` | Criado pelo estudante ou reenviado depois de corrigir | Sim (`PUT`), até ser validado ou devolvido |
| `VALIDADO` | Supervisor | Não |
| `DEVOLVIDO` | Supervisor, com um comentário de 5 a 1000 caracteres | Sim, durante **3 dias** a contar da devolução (`app.estagios.prazo-correcao-dias`). Ao gravar volta a `SUBMETIDO`. Depois do prazo fica fixo e conta como "devolvido não corrigido". |

**Campos guardados para os indicadores:**
- `noPrazo`: indica se a primeira submissão foi feita dentro do prazo;
- `submetidoEm`, `validadoEm`, `devolvidoEm`;
- quem validou ou devolveu.

**Validação:**
- O supervisor do estágio valida ou devolve cada registo `SUBMETIDO`.
- **Em lote** (`validar-lote`), envia uma lista de ids, até 100. Só se aceitam ids de registos `SUBMETIDO` deste estágio; se algum falhar, nenhum é validado (422 com a lista dos que falharam).
- Pode validar também depois de o estágio estar `CONCLUIDO` ou `INTERROMPIDO`.

## 4. Dias especiais (supervisor)

- **Marcar:** o supervisor marca uma data como `FERIADO_DISPENSA` ou `FALTA_JUSTIFICADA`, com uma nota até 500 caracteres.
- **Datas:** dentro do estágio (do início, ou do início efetivo, até ao fim); podem ser futuras.
- **Uma marcação por data.**
- **Registo existente:** recusa-se se o dia já tiver um registo `VALIDADO`. Se o registo estiver `SUBMETIDO` ou `DEVOLVIDO`, também se recusa: primeiro decide-se o registo.
- **Apagar** é possível enquanto o estágio não está em estado final.

## 5. Tarefas

**Criar (supervisor):** título de 3 a 150 caracteres, descrição até 2000 caracteres e data prevista (≥ hoje). O estado inicial é `ABERTA`. Editar só é possível enquanto está `ABERTA`.

**Conclusão por silêncio:**
- **O estudante conclui** e a tarefa passa logo a `CONCLUIDA`. Guarda-se `concluidaEm`, `concluidaPor` e `noPrazo` (`concluidaEm` ≤ data prevista, no fim do dia, hora de Luanda).
- **O supervisor pode reabrir** durante **3 dias** a contar da conclusão pelo estudante (`app.estagios.prazo-reabrir-tarefa-dias`), com um motivo de 5 a 1000 caracteres.
  - A tarefa volta a `ABERTA`, `reaberturas` aumenta 1 e fica registado no histórico da tarefa.
  - Ao concluir de novo, `noPrazo` volta a ser calculado.
  - Depois dos 3 dias a conclusão é definitiva.
- **O supervisor também pode concluir.** Nesse caso fica definitiva logo, sem prazo para reabrir.
- **Cancelar:** só o supervisor, só em `ABERTA`, com motivo.

**Ligação ao diário.** É feita pelo estudante, no próprio registo (`tarefaIds`). Uma tarefa já concluída mantém os registos que tinha.

O detalhe da tarefa mostra os registos ligados e o histórico (concluída, reaberta, cancelada, com quem e quando).

**Estágio parado:** nada se cria nem se conclui com o estágio `CONCLUIDO` ou `INTERROMPIDO`. O supervisor pode ainda reabrir dentro do prazo.

## 6. Observações (orientador)

- **Escrever:** o orientador do estágio escreve uma observação de 3 a 2000 caracteres, sobre o estágio ou sobre um registo concreto (`registoId`, que tem de ser deste estágio).
- **Quando:** em qualquer estado, incluindo os finais. É útil para o parecer final.
- **Editar ou apagar:** só o autor, nas primeiras **24 horas** (`app.estagios.prazo-editar-observacao-horas`).
- **Quem vê:** o estudante, o supervisor e a empresa, o orientador e a coordenação.

## 7. Resumo e indicadores

`GET /api/estagios/{id}/resumo`. É calculado no momento e não fica guardado. Hoje = data de Luanda.

| Indicador | Cálculo |
|---|---|
| `diasPrevistos` | Dias de trabalho entre `inicioEfetivo` e min(hoje, `dataFim`), menos os `FERIADO_DISPENSA` e `FALTA_JUSTIFICADA` |
| `diasComRegisto` | Dias previstos com registo `SUBMETIDO` ou `VALIDADO`, ou `DEVOLVIDO` ainda dentro do prazo de correção |
| `faltasJustificadas` | Número de `FALTA_JUSTIFICADA` |
| `diasEmFalta` | Dias previstos sem registo válido e com o prazo de registo já passado |
| `assiduidade` | `diasComRegisto` ÷ (`diasComRegisto` + `diasEmFalta`), em %; `null` se não houver dias |
| `pontualidade` | Registos com `noPrazo` ÷ total de registos, em % |
| `horasValidadas`, `horasSubmetidas`, `horasPrevistas` | As horas previstas são `horasSemanais` × semanas decorridas (dias desde o `inicioEfetivo` ÷ 7, com 1 casa decimal) |
| `horasExtra` | Horas validadas em dias fora dos dias de trabalho |
| `registos` | Contagem por estado e devolvidos não corrigidos |
| `tarefas` | Atribuídas, concluídas, concluídas no prazo, canceladas, abertas atrasadas e total de reaberturas |
| `observacoes` | Número de observações do orientador |

Os dias ainda dentro do prazo de registo **não** contam como falta. Antes do início efetivo, todos os números são 0 ou `null`.

## 8. Tarefa automática

`TransicoesEstagioJob`, de hora a hora, hora de Luanda (`app.estagios.transicoes-cron`):

- **Iniciar:** estágios em `EM_PREPARACAO` com `dataInicio` ≤ hoje e sem pendências passam a `EM_CURSO`, com `inicioEfetivo` = hoje.
- **Concluir:** estágios em `EM_CURSO` com `dataFim` < hoje passam a `CONCLUIDO`.

**Regras do processamento:**
- Cada estágio é tratado na sua própria transação, com bloqueio da linha.
- Um erro num estágio não trava os outros.
- Cada passagem fica no histórico com origem `SISTEMA`.

## 9. Quem vê o quê

| Perfil | Estágios que vê | O que pode fazer |
|---|---|---|
| Estudante | O seu (`/meu` e pelo id) | Registos, concluir tarefas, pedir interrupção |
| Empresa (responsável) | Os da sua empresa | Preparação, trocar supervisor, data de fim, pedir interrupção; ler tudo |
| Supervisor | Aqueles em que é o supervisor atual | Validar e devolver registos, dias especiais, tarefas; ler tudo |
| Orientador | Aqueles em que é o orientador atual | Observações; ler tudo |
| Coordenação (INSTITUICAO) | Os dos estudantes da sua instituição | Orientador, interromper, responder a pedidos; ler tudo |
| ADMIN | Todos | Só leitura |

Um estágio fora do alcance de quem pede dá **404**, como nas fases anteriores.

## 10. Rotas

**Estágio** (`/api/estagios`)
- `GET /` (filtros `estado`, `atrasado`, paginado) · `GET /meu` · `GET /{id}` (com `pendencias` e `atrasado`)
- `GET /{id}/resumo` · `GET /{id}/historico`
- `PUT /{id}/preparacao` (empresa)
- `PATCH /{id}/supervisor` e `PATCH /{id}/data-fim` (empresa)
- `PATCH /{id}/orientador` (coordenação)
- `POST /{id}/interromper` (coordenação)
- `POST /{id}/pedidos-interrupcao` (estudante, empresa) · `GET /{id}/pedidos-interrupcao`
- `POST /api/pedidos-interrupcao/{id}/aceitar` e `POST /api/pedidos-interrupcao/{id}/recusar` (coordenação)

**Registos**
- `POST /api/estagios/{id}/registos` (estudante) · `GET /api/estagios/{id}/registos?de&ate&estado` (paginado, por data decrescente)
- `PUT /api/registos/{id}` (estudante)
- `POST /api/registos/{id}/validar` e `POST /api/registos/{id}/devolver` (supervisor)
- `POST /api/estagios/{id}/registos/validar-lote` (supervisor)

**Dias especiais**
- `GET /api/estagios/{id}/dias-especiais` · `POST /api/estagios/{id}/dias-especiais` (supervisor)
- `DELETE /api/dias-especiais/{id}` (supervisor)

**Tarefas**
- `GET /api/estagios/{id}/tarefas?estado` · `POST /api/estagios/{id}/tarefas` (supervisor)
- `GET /api/tarefas/{id}` · `PUT /api/tarefas/{id}` (supervisor)
- `POST /api/tarefas/{id}/concluir` (estudante ou supervisor)
- `POST /api/tarefas/{id}/reabrir` e `POST /api/tarefas/{id}/cancelar` (supervisor)

**Observações**
- `GET /api/estagios/{id}/observacoes?registoId` · `POST /api/estagios/{id}/observacoes` (orientador)
- `PUT /api/observacoes/{id}` e `DELETE /api/observacoes/{id}` (autor, até 24 h)

## 11. Modelo de dados (`V15__estagios.sql`)

**`estagio`**
- `id`;
- `candidatura_id` (único), `estudante_id`, `vaga_id`, `empresa_id`;
- `supervisor_id` e `orientador_id` (podem ser vazios);
- `estado`;
- `data_inicio`, `data_fim`, `inicio_efetivo`, `horas_semanais`, `dias_trabalho` (texto, por exemplo `MONDAY,TUESDAY`);
- `motivo_interrupcao`, `criado_em`, `atualizado_em`, `versao`.

**Restante:**
- **`estagio_historico`:** `estagio_id`, `evento`, `origem` (`ESTUDANTE`/`EMPRESA`/`SUPERVISOR`/`COORDENACAO`/`SISTEMA`), `autor_id`, `detalhe`, `criado_em`.
- **`pedido_interrupcao`:** `estagio_id`, `pedido_por_id`, `origem`, `motivo`, `estado` (`ABERTO`/`ACEITE`/`RECUSADO`), `resposta`, `respondido_por_id`, `respondido_em`, `criado_em`. Índice único parcial em `estagio_id` onde `estado = 'ABERTO'`.
- **`registo_diario`:** `estagio_id`, `data` (único com `estagio_id`), `atividades`, `horas` numeric(3,1), `estado`, `no_prazo`, `comentario_devolucao`, `submetido_em`, `devolvido_em`, `validado_em`, `decidido_por_id`, `versao`.
- **`registo_tarefa`:** `registo_id`, `tarefa_id`, com chave composta.
- **`dia_especial`:** `estagio_id`, `data` (único com `estagio_id`), `tipo`, `nota`, `criado_por_id`, `criado_em`.
- **`tarefa`:** `estagio_id`, `titulo`, `descricao`, `data_prevista`, `estado`, `concluida_em`, `concluida_por_id`, `conclusao_pelo_estudante`, `no_prazo`, `reaberturas`, `motivo_cancelamento`, `criado_por_id`, `criado_em`, `versao`.
- **`tarefa_historico`:** `tarefa_id`, `evento`, `autor_id`, `detalhe`, `criado_em`.
- **`observacao`:** `estagio_id`, `registo_id` (pode ser vazio), `autor_id`, `texto`, `criado_em`, `editado_em`.

## 12. Configuração

```yaml
app:
  estagios:
    prazo-registo-dias: 3
    prazo-correcao-dias: 3
    prazo-reabrir-tarefa-dias: 3
    prazo-editar-observacao-horas: 24
    duracao-maxima-meses: 12
    transicoes-cron: "0 5 * * * *"   # de hora a hora
```

## 13. Organização do código

Pacote novo `estagios/` (o pacote vazio `acompanhamento/` é removido):
- `entity/`, `repository/`, `dto/`;
- `service/`:
  - `EstagioService` (criação, preparação, alterações, interrupção);
  - `AcessoEstagio` (quem pode o quê, devolve 404);
  - `RegistoService`, `TarefaService`, `DiaEspecialService`, `ObservacaoService`;
  - `ResumoEstagio` (classe pura: recebe os dados e o "hoje" e devolve os indicadores);
  - `Pendencias`, `TransicoesEstagioJob`;
- `controller/`.

**Alterações a código existente:**
- `CandidaturaService.confirmar` cria o estágio;
- `candidatar` e as recomendações usam a nova regra de "estágio ativo".

## 14. Erros

O padrão é o das fases anteriores:

| Código | Quando |
|---|---|
| 400 | Formato inválido |
| 404 | Recurso fora do alcance de quem pede |
| 409 | Duplicados: registo da mesma data, dia especial repetido, pedido aberto, conflito de versão |
| 422 | Regras: prazos, estados, supervisor de outra empresa, data fora da janela |

## 15. Testes

**Unitários:**
- transições e pendências;
- datas aceites no registo, com um relógio fixo e o fuso de Luanda (incluindo o limite de 3 dias à meia-noite);
- devolução e prazo de correção;
- validação em lote (tudo ou nada);
- dias especiais contra registos;
- tarefas: conclusão por silêncio, reabertura dentro e fora do prazo, concluída pelo supervisor;
- observações no limite das 24 h;
- `ResumoEstagio`, com casos que fecham as contas: feriados, faltas justificadas, sábado extra, dias ainda no prazo, devolvido expirado;
- permissões por perfil;
- a nova regra da Fase 2.

**De ponta a ponta (`scripts/e2e-fase4.sh`):**
1. Candidatura confirmada → estágio `EM_PREPARACAO` com pendências.
2. Empresa prepara, coordenação atribui orientador, documentos validados → a tarefa automática (com o cron do teste de 5 em 5 s) inicia o estágio.
3. Registos com datas passadas (início ajustado na base) → validação, devolução, correção, lote.
4. Dia especial, tarefa concluída pelo estudante e reaberta, observação.
5. Resumo com números esperados.
6. Pedido de interrupção recusado; data de fim no passado (por SQL) → `CONCLUIDO`.
7. Outro estudante: estágio interrompido → volta a poder candidatar-se.

Os e2e das fases 1 a 3 e da segurança continuam a passar.
