# Fase 5 — Presença e avaliação do estágio

**Data:** 2026-10-30
**Estado:** proposto (partes 1, 2 e 3 aprovadas em conversa)

**Fontes:**
- *Regulamento para a Disciplina de Estágio Supervisionado nos cursos do INSUTEC* (2021);
- *Modelo para avaliação de estágios pelas empresas*.

Ambos foram partilhados pelo utilizador.

**Implementação** em duas partes, cada uma com plano, branch e revisão próprios:
- **5A — Presença:** §1–§3.
- **5B — Avaliação:** §4–§9.

## Objetivo

- Tornar a assiduidade **verificável**:
  - entrada e saída marcadas com a hora do servidor;
  - localização no momento;
  - horário definido pela empresa;
  - avisos para o supervisor.
- Avaliar o estágio **como manda o regulamento do INSUTEC**:
  - ficha oficial da empresa, com 8 critérios de 1 a 5;
  - classificação do relatório pelos critérios a) a h) do art. 5.º.
- A automação **sugere e prova**; as pessoas decidem.

## Fora do âmbito

- **Estágio interno** (no INSUTEC, supervisionado por um professor). Fica para uma fase seguinte.
- **Notificações e email:** Fase 6.
- **Assinatura digital certificada da ficha:** a submissão pela conta do supervisor conta como assinatura.
- **Geração de PDF no servidor:** a versão para imprimir da ficha é feita pelo frontend.
- **Verificação do conteúdo do relatório** (formatação do art. 4.º, número de páginas): é o orientador quem avalia.

## Decisões (com as alternativas consideradas)

| # | Decisão | Alternativas consideradas | Porquê |
|---|---|---|---|
| D1 | A nota segue o regulamento: critérios a) a g) do relatório, dados pelo orientador, mais h) = ficha da empresa | "Nota base automática 40 % + supervisor 30 % + relatório 30 %", proposto antes de conhecer o regulamento | O art. 1.º diz que a avaliação se faz pelo relatório, e o art. 5.º põe a avaliação da empresa dentro dele. Uma nota fora do regulamento podia não ser aceite pela instituição |
| D2 | A ficha da empresa é exatamente o modelo oficial: 8 critérios, de 1 a 5 | Critérios próprios de 0 a 20 | É o documento que a instituição já usa e que as empresas conhecem |
| D3 | A automação sugere a assiduidade e a pontualidade da ficha a partir da presença; o supervisor aceita ou muda | Nota calculada sem intervenção; ou sem sugestão | O utilizador pediu "regulamento, mas com automação". A sugestão poupa trabalho e dá prova, e a decisão continua humana, como no modelo oficial |
| D4 | Entrada e saída com a hora do servidor; o estudante não escreve as horas | Horas escritas pelo estudante (Fase 4); entrada e saída escritas à mão | Ideia do utilizador: a hora do servidor não se manipula e dispensa um campo |
| D5 | Localização no momento da entrada e da saída, comparada com um local e um raio definidos pela empresa | Código diário no local (QR); só a validação do supervisor | Escolha do utilizador. Dificulta "confirmar a partir de casa" sem trabalho diário extra para a empresa. A localização pode ser falsificada; a garantia final é o supervisor |
| D6 | Horário (entrada, saída, pausa) definido pela empresa e alterável pela empresa ou pelo supervisor; avisos `ATRASO` e `SAIDA_ANTECIPADA` com 15 min de tolerância | Só horas semanais | Pedido do utilizador: a empresa define o início do dia. As horas semanais passam a ser calculadas |
| D7 | Os avisos não bloqueiam nada: quem decide é o supervisor | Recusar a entrada fora do raio | O GPS falha dentro de edifícios e há situações legítimas (por exemplo, uma reunião noutro local). Bloquear ia gerar faltas injustas |
| D8 | Nova ação "Marcar falta" → registo `FALTA`, definitivo | Só devolver | Antes, um estudante que registasse um dia em que não esteve só podia ser devolvido, e corrigia e reenviava |
| D9 | Mínimo de 80 h: verificado na preparação (horas previstas) e no fecho (horas validadas) | Só no fecho | O regulamento exige 80 h. Apanhar o problema na preparação evita descobri-lo no fim |
| D10 | Relatório intercalar opcional, desligado por omissão | Obrigatório | O regulamento não o prevê; fica disponível se a coordenação o quiser |
| D11 | Ficha submetida pela conta do supervisor = ficha assinada; versão para imprimir no frontend | Upload de PDF assinado e carimbado | Evita papel e uploads. O art. 3.º, ponto 9, pede a síntese da empresa no relatório: o estudante imprime-a a partir do sistema |
| D12 | Pesos iguais nos 8 critérios por omissão, configuráveis | Pesos fixos | O regulamento não define pesos |
| D13 | Aprovado com 10 valores ou mais (configurável) | — | Escala angolana de 0 a 20 |
| D14 | Fecho só pelo orientador; reabertura só pela coordenação, com motivo | Coordenação fecha; sem reabertura | Segue o modelo de acompanhamento: o orientador avalia, e a coordenação corrige erros |

---

# Parte 5A — Presença

## 1. Horário, modalidade e local (preparação do estágio)

`PUT /api/estagios/{id}/preparacao` (empresa) passa a receber:

| Campo | Regras |
|---|---|
| `supervisorId`, `dataInicio`, `dataFim`, `diasTrabalho` | Como na Fase 4 |
| `horaEntrada`, `horaSaida` | `HH:mm`; a saída tem de ser depois da entrada |
| `pausaMinutos` | 0 a 180; por omissão 60 |
| `modalidade` | `PRESENCIAL`, `HIBRIDO` ou `REMOTO` |
| `diasPresenciais` | Só em `HIBRIDO`: um subconjunto, não vazio, de `diasTrabalho` |
| `local` `{latitude, longitude, raioMetros}` | Obrigatório se não for `REMOTO`. Latitude de −90 a 90, longitude de −180 a 180, raio de 100 a 2000 (por omissão 300) |

**Deixa de existir:** o campo `horasSemanais` sai do pedido.

**Horas semanais**, calculadas e devolvidas na resposta:
- fórmula: horas diárias × nº de dias de trabalho, sendo as horas diárias `horaSaida − horaEntrada`, menos a pausa só se passar de 6 h (decisão do utilizador, 2026-10-31), arredondadas a 0,5;
- **limites:** têm de estar entre 4 e 60; fora disso dá 422 `"O horário dá X horas semanais; deve estar entre 4 e 60."`

**Horas previstas do estágio:**
- fórmula: horas diárias × dias de trabalho entre `dataInicio` e `dataFim`;
- **mínimo:** se forem menos de 80 (`app.avaliacao.horas-minimas`), dá 422 `"O estágio prevê X horas; o mínimo é 80."`

**Novas pendências:**
- `"Falta o local do estágio."` (só se a modalidade não for `REMOTO`);
- `"Falta o horário."`

**Estágios já preparados na Fase 4** (sem horário): continuam com `horasSemanais` gravado e sem local. Têm a pendência do horário **só** se ainda estiverem `EM_PREPARACAO`; os que já estão em curso não são afetados.

**`PATCH /api/estagios/{id}/horario`** (empresa ou supervisor do estágio, só em `EM_CURSO`):
- recebe `{horaEntrada, horaSaida, pausaMinutos}`, com as mesmas regras;
- conta só para os dias seguintes, porque o dia de hoje fica com o horário que tinha à entrada;
- fica no histórico com o evento `HORARIO_ALTERADO`, por exemplo `"08:00–17:00 → 07:30–16:30"`.

## 2. Marcação do dia

**O horário de cada registo.** A entrada guarda no registo uma cópia do horário em vigor (`horaEntradaPrevista`, `horaSaidaPrevista`, `pausaMinutos`). Assim, os avisos de um dia não mudam se o horário mudar depois.

### "Cheguei" — `POST /api/estagios/{id}/presenca/entrada` (estudante)

O corpo é opcional: `{latitude, longitude, precisaoMetros}`.

**Regras:**
- o estágio tem de estar `EM_CURSO`;
- hoje (Luanda) tem de estar entre `inicioEfetivo` e `dataFim`;
- hoje não pode ser um dia especial;
- se já houver registo hoje → 409 `"Já marcou a entrada hoje."`

**O que faz:**
- cria um `registo_diario` no estado novo **`ABERTO`**, com `entradaEm` = agora (servidor);
- guarda a localização e a distância ao local;
- calcula os avisos da entrada.

**Num dia fora dos dias de trabalho:** a entrada é aceite (horas extra), sem os avisos de horário.

### "Saí" — `POST /api/estagios/{id}/presenca/saida` (estudante)

**Corpo:** `{atividades, tarefaIds, latitude, longitude, precisaoMetros}`.

**Regras:**
- tem de haver um registo `ABERTO` **hoje**; se não houver → 422 `"Ainda não marcou a entrada hoje."`

**Horas do dia:**
- base: `saida − entrada`;
- se essa diferença passar de 6 h, desconta-se a pausa;
- arredonda **para baixo** à meia hora;
- máximo de 12 h, mínimo de 0,5 h;
- se ficar abaixo de 0,5 h → 422 `"Esteve menos de meia hora; não é possível fechar o dia."`

**Resultado:** o registo passa a `SUBMETIDO`, com `noPrazo = true`.

### Saída esquecida — `PUT /api/registos/{id}/saida` (estudante)

**Corpo:** `{horaSaida: "HH:mm", atividades, tarefaIds}`.

**Regras:**
- só para um registo `ABERTO`;
- dentro do prazo de registo (data + 3 dias);
- `horaSaida` tem de ser depois da entrada e no mesmo dia.

**Resultado:** horas calculadas como acima, aviso `SAIDA_MANUAL`, estado `SUBMETIDO`.

### Registo tardio — `POST /api/estagios/{id}/registos` (estudante)

- **Mantém-se** para dias sem marcação dentro do prazo, com as horas escritas à mão como na Fase 4.
- **Aviso:** `SEM_MARCACAO`.
- **Regra nova:** não se pode fazer para **hoje** → 422 `"Para hoje use a marcação de entrada e saída."`

### Registo esquecido em `ABERTO`

Um registo que fica `ABERTO` para lá do prazo continua `ABERTO`:
- não conta como presença;
- o supervisor pode marcá-lo como falta;
- no fecho da avaliação conta como **por decidir**.

## 3. Avisos e decisão do supervisor

| Aviso | Regra | Dias em que se verifica |
|---|---|---|
| `ATRASO` | `entradaEm` > `horaEntradaPrevista` + tolerância (15 min) | Dias de trabalho |
| `SAIDA_ANTECIPADA` | `saidaEm` < `horaSaidaPrevista` − tolerância | Dias de trabalho |
| `FORA_DO_LOCAL` | Distância da entrada **ou** da saída > raio + `precisaoMetros` (limitada a 100 m) | Dias presenciais (`PRESENCIAL`, ou `HIBRIDO` em `diasPresenciais`) |
| `SEM_LOCALIZACAO` | Entrada ou saída sem coordenadas | Dias presenciais |
| `SAIDA_MANUAL` | Saída escrita à mão | — |
| `SEM_MARCACAO` | Registo tardio | — |

- **Distância:** fórmula de Haversine (raio da Terra de 6 371 km), em metros inteiros.
- **Sem bloqueios:** os avisos não bloqueiam nenhuma ação.
- **Configuração:** `app.estagios.tolerancia-minutos: 15`.

**Marcar falta — `POST /api/registos/{id}/falta`** (supervisor), com `{motivo}` de 5 a 1000 caracteres:
- em `ABERTO` ou `SUBMETIDO` → **`FALTA`**, que é final e não se edita;
- num registo `VALIDADO` → 422 `"Um registo validado não pode ser marcado como falta."`

**Privacidade:**
- **Quem vê as coordenadas e a distância:** só o supervisor do estágio e a coordenação (e o ADMIN, só em leitura).
- **O que vê o estudante, a empresa e o orientador:** os avisos, sem as coordenadas.
- **Quando se recolhe a localização:** só no momento dos dois botões.

**Mudanças no resumo da Fase 4:**
- **Presença:** um dia conta como presente se tiver registo `VALIDADO`, `SUBMETIDO` ou `DEVOLVIDO` dentro do prazo. `FALTA` conta como falta e `ABERTO` não conta.
- **Novos indicadores:** `pontualidadeChegada` (dias sem `ATRASO` ÷ dias com entrada marcada) e `avisos` (contagem por tipo).

---

# Parte 5B — Avaliação

## 4. Nascimento e estados

A `avaliacao` é criada na mesma transação em que `TransicoesEstagio.iniciarSePronto` passa o estágio a `EM_CURSO` (ajustado no plano da 5B, 2026-10-31, porque o relatório intercalar opcional é entregue a meio do estágio). A V20 cria-a também para os estágios já em curso ou concluídos.
- Há uma por estágio.
- A ficha, o relatório final, a classificação e o fecho só são possíveis depois de o estágio estar `CONCLUIDO`.
- Os estágios `INTERROMPIDO` não são avaliados: as rotas dão 404.

| Estado | Significado |
|---|---|
| `EM_CURSO` | À espera da ficha, do relatório e da classificação |
| `FECHADA` | Nota final, resultado e parecer gravados; imutável |
| `REABERTA` | Reaberta pela coordenação; volta a ser editável e fecha-se outra vez com `fechar` |

**Datas** (calculadas na hora a partir de `estagio.dataFim`, que pode mudar durante o estágio; não ficam guardadas):
- `prazoFicha` = fim + 7 dias;
- `prazoRelatorio` = fim + 15 dias;
- `prazoIntercalar` = data do meio do estágio + 7 dias, se o relatório intercalar estiver ligado.

## 5. Ficha da empresa (supervisor)

**Cabeçalho**, automático e só de leitura, exceto onde se diz:
- nome e nº de estudante;
- empresa;
- **tipo** (`PUBLICA` ou `PRIVADA`), **setor** (`setorAtividade`) e **localidade**: se estiverem vazios, são editáveis na ficha e ficam gravados na empresa;
- supervisor;
- **nº total de horas** = soma das horas dos registos `VALIDADO`.

**Critérios, de 1 a 5:**

| Grupo | Critérios |
|---|---|
| I. Aspetos técnicos | `DESEMPENHO`, `RIGOR_INICIATIVA`, `DOMINIO_TECNICO`, `TRABALHO_EQUIPA` |
| II. Ambiente sociolaboral | `ASSIDUIDADE`, `PONTUALIDADE`, `RELACOES_HUMANAS`, `RESPONSABILIDADE` |

Escala: 5 Excelente · 4 Muito bom · 3 Bom · 2 Regular · 1 Insuficiente.

**Sugestões automáticas** (D3), com escalões configuráveis em `app.avaliacao.escaloes-sugestao: [95, 85, 75, 60]`:
- `ASSIDUIDADE`: a partir de `assiduidade` %;
- `PONTUALIDADE`: a partir de `pontualidadeChegada` %;
- escalões: ≥ 95 → 5 · ≥ 85 → 4 · ≥ 75 → 3 · ≥ 60 → 2 · abaixo → 1;
- sem dados → sem sugestão.

**Prova** devolvida com a ficha:
- dias previstos, presentes, faltas, faltas justificadas;
- atrasos;
- avisos por tipo;
- horas validadas.

**Rotas:**
- `GET /api/estagios/{id}/avaliacao/ficha`: supervisor; empresa, estudante e orientador em leitura, depois de submetida.
- `PUT …/ficha`: supervisor. Recebe `{criterios: {DESEMPENHO: 4, …}, comentario, dadosEmpresa: {tipo, setorAtividade, localidade}}`, guarda um rascunho e aceita valores parciais.
- `POST …/ficha/submeter`: supervisor.
  - exige os 8 critérios, cada um um inteiro de 1 a 5;
  - exige tipo, setor e localidade preenchidos;
  - grava `submetidaEm`;
  - o **resultado final** = média dos 8, com 1 casa decimal.
- **Corrigir depois de submeter:** pode-se com `PUT`, até a avaliação ser fechada. Cada alteração depois de submetida fica no histórico.
- **Ficha fora de prazo:** é aceite, mas fica marcada `foraDoPrazo`.

## 6. Relatórios (estudante)

- **Relatório final:** `POST /api/estagios/{id}/avaliacao/relatorio-final`, em multipart com `ficheiro` PDF de 10 MB no máximo (`ValidadorPdf` da Fase 1).
- **Prazo:** substitui-se até o orientador guardar a primeira classificação. Depois disso dá 422 `"O relatório já está a ser classificado."`
- **Pontualidade:** `noPrazo` = entregue até `prazoRelatorio` (fim do dia, Luanda).
- **Descarregar:** `GET …/relatorio-final/ficheiro`, pelo estudante, orientador, coordenação e ADMIN. O supervisor e a empresa não o veem: o relatório é académico.
- **Relatório intercalar** (só com `app.avaliacao.relatorio-intercalar: true`):
  - entrega: `POST …/relatorio-intercalar`;
  - comentário do orientador, sem nota: `POST …/relatorio-intercalar/comentario`;
  - desligado → 404.

## 7. Classificação e fecho (orientador)

**Classificação — `PUT /api/estagios/{id}/avaliacao/classificacao`:**

```json
{ "criterios": { "A": 15, "B": 14.5, "C": 16, "D": 13, "E": 17, "F": 15, "G": 12 },
  "comentarios": { "D": "Enquadramento teórico curto." },
  "parecer": "..." }
```

- critérios a) a g) de 0 a 20, em meios valores;
- pode guardar valores parciais;
- **h)** = resultado da ficha × 4 (de 1–5 para 4–20), calculado e só de leitura.

**Nota final:**
- média pesada dos critérios presentes, com pesos em `app.avaliacao.pesos` (A–H, por omissão todos 1);
- 1 casa decimal, arredondada a meio para cima;
- **resultado:** `APROVADO` se ≥ `app.avaliacao.nota-aprovacao` (10), senão `REPROVADO`.

**Fecho — `POST /api/estagios/{id}/avaliacao/fechar`.** Corpo opcional: `{"semFicha": true}` ou `{"semRelatorio": true}`, só depois dos prazos.

**Regras de fecho**, verificadas por esta ordem:
1. **Registos `SUBMETIDO` ou `ABERTO`** → 422 `"Há N registos por decidir."`
2. **Ficha não submetida:**
   - antes de `prazoFicha` → 422 `"A ficha da empresa ainda não foi submetida."`;
   - depois do prazo, com `semFicha` → fecha sem h), com os pesos reajustados e a marca `SEM_FICHA`.
3. **Relatório final não entregue:**
   - antes de `prazoRelatorio` → 422 `"O relatório final ainda não foi entregue."`;
   - depois do prazo, com `semRelatorio` → `REPROVADO` com o motivo `"Relatório não entregue."` e sem nota.
4. **Classificação incompleta** (algum critério de a) a g) em falta) → 422 `"Faltam critérios por classificar: B, D."`
5. **Parecer em falta** (menos de 20 caracteres) → 422 `"O parecer é obrigatório."`
6. **Horas validadas abaixo de 80** → fecha com a nota calculada, mas com o resultado **`REPROVADO`** e o motivo `"Horas insuficientes (X de 80)."`

**Ao fechar:**
- ficam guardados as notas dos critérios, h), a nota final, o resultado, o motivo, o parecer, as horas validadas e `fechadaEm`;
- o histórico regista o evento `FECHADA`.

**Reabertura — `POST /api/estagios/{id}/avaliacao/reabrir`** (coordenação), com `{motivo}` de 10 a 1000 caracteres:
- o estado passa a `REABERTA`;
- os critérios e o parecer mantêm-se e voltam a ser editáveis;
- o histórico regista `REABERTA`, com o motivo.

## 8. Quem vê o quê

| Quem | Vê |
|---|---|
| Estudante | Durante o estágio: os indicadores. A ficha depois de submetida (para a pôr no relatório). Os critérios, a nota, o resultado e o parecer **só depois de `FECHADA`** |
| Supervisor | A sua ficha e os prazos. Não vê a nota |
| Empresa | A ficha depois de submetida. Não vê a nota |
| Orientador do estágio | Tudo |
| Coordenação da instituição | Tudo |
| ADMIN | Tudo, só em leitura |

`GET /api/avaliacoes?estado=&pendentes=true`:
- **para o orientador:** as suas avaliações;
- **para a coordenação:** as da instituição;
- `pendentes`: avaliações não fechadas, com a ficha e o relatório presentes ou com os prazos passados.

## 9. Modelo de dados

**V19 (5A):**
- **`estagio`:**
  - `modalidade`, `dias_presenciais`;
  - `local_latitude`, `local_longitude`, `local_raio_metros`;
  - `hora_entrada`, `hora_saida`, `pausa_minutos`.
  - O `horas_semanais` existente passa a ser calculado e gravado.
- **`registo_diario`:**
  - `entrada_em`, `entrada_latitude`, `entrada_longitude`, `entrada_distancia_metros`;
  - as mesmas quatro colunas para a saída;
  - `hora_entrada_prevista`, `hora_saida_prevista`, `pausa_minutos`;
  - `avisos` (texto, por exemplo `ATRASO,FORA_DO_LOCAL`);
  - `motivo_falta`;
  - `horas` passa a poder ser nulo enquanto `ABERTO`;
  - os estados `ABERTO` e `FALTA` passam a ser válidos.

**V20 (5B):**
- **`empresa`:** `tipo` (`PUBLICA` ou `PRIVADA`) e `localidade`.
- **`avaliacao`:**
  - `estagio_id` (único), `estado`;
  - os prazos;
  - `nota_final` numeric(4,1), `resultado`, `motivo_resultado`, `sem_ficha`;
  - `parecer`, `horas_validadas`;
  - `fechada_em`, `fechada_por_id`;
  - `versao`.
- **`ficha_empresa`:**
  - `avaliacao_id` (único);
  - as 8 colunas dos critérios (smallint, 1–5);
  - `sugestao_assiduidade`, `sugestao_pontualidade`;
  - `comentario`, `resultado` numeric(2,1), `horas_total`;
  - `submetida_em`, `fora_do_prazo`, `supervisor_id`.
- **`relatorio_estagio`:**
  - `avaliacao_id`, `tipo` (`INTERCALAR` ou `FINAL`), único por avaliação e tipo;
  - `ficheiro_id`, `entregue_em`, `no_prazo`;
  - `comentario_orientador`.
- **`classificacao_criterio`:** `avaliacao_id`, `criterio` (A–G), `nota` numeric(3,1), `comentario`.
- **`avaliacao_historico`:** evento, autor, detalhe, data.

## 10. Configuração

```yaml
app:
  estagios:
    tolerancia-minutos: 15
  avaliacao:
    horas-minimas: 80
    prazo-ficha-dias: 7
    prazo-relatorio-dias: 15
    relatorio-intercalar: false
    nota-aprovacao: 10
    escaloes-sugestao: [95, 85, 75, 60]
    pesos: { A: 1, B: 1, C: 1, D: 1, E: 1, F: 1, G: 1, H: 1 }
```

## 11. Testes

**Unitários (5A):**
- Haversine (dois pontos conhecidos);
- avisos:
  - atraso exatamente na tolerância (não conta) e um minuto depois (conta);
  - fora do raio com e sem a margem de precisão;
  - dia remoto;
  - dia híbrido não presencial;
- horas com e sem pausa, arredondamento e máximos;
- entrada repetida → 409;
- saída sem entrada → 422;
- saída manual dentro e fora do prazo;
- registo tardio para hoje → 422;
- falta em `VALIDADO` → 422;
- horas semanais e horas previstas abaixo de 80;
- privacidade das coordenadas por perfil.

**Unitários (5B):**
- sugestões nos limites de cada escalão;
- resultado da ficha;
- h) = ficha × 4;
- nota com e sem ficha (pesos reajustados);
- cada regra de fecho pela ordem indicada;
- reprovação por horas e por relatório;
- reabertura;
- visibilidade da nota antes e depois do fecho.

**De ponta a ponta:**
- **`scripts/e2e-fase5a.sh`:** entrada e saída dentro e fora do raio, sem localização, atraso por SQL, saída manual, falta, horário alterado.
- **`scripts/e2e-fase5b.sh`:** estágio concluído por SQL → ficha com sugestões → relatório → classificação → fecho → reabertura → fecho; um segundo estágio sem relatório → `REPROVADO`.
- **Fases anteriores:** os testes completos continuam a passar, com o `e2e-fase4.sh` adaptado à preparação nova (horário e local).

## 12. Documentação

Cada decisão D1–D14 fica escrita, com as alternativas, em `docs/02`; os fluxos de presença e de avaliação em `docs/04`; as páginas `docs/api/estagios.md` (presença) e `docs/api/avaliacoes.md` (nova); o modelo de dados em `03`; a configuração em `05`; os testes em `06`; o estado em `07`; e o histórico no README.
