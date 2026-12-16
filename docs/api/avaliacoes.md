# Avaliação do estágio — `/api/estagios/{id}/avaliacao` (Fase 5B)

[← Guia da API](README.md)

A avaliação segue o **Regulamento da Disciplina de Estágio Supervisionado do INSUTEC** e o **Modelo de avaliação de estágios pelas empresas**.

| Peça | Quem a faz | O que é |
|---|---|---|
| **Ficha da empresa** | Supervisor | O modelo oficial: 8 critérios de 1 a 5. O sistema sugere a assiduidade e a pontualidade a partir da presença (Fase 5A) |
| **Relatório final** | Estudante | PDF (máx. 10 MB) |
| **Classificação** | Orientador | Critérios a) a g) do art. 5.º, de 0 a 20; **h)** = resultado da ficha × 4 |
| **Fecho** | Orientador | Nota final, resultado (aprovado com ≥ 10) e parecer |
| **Reabertura** | Coordenação | Com motivo |

A avaliação **nasce quando o estágio começa**. A ficha, o relatório final, a classificação e o fecho só ficam disponíveis depois de o estágio estar `CONCLUIDO`; antes disso dão 422 `A avaliação só começa quando o estágio terminar.` Um estágio `INTERROMPIDO` não é avaliado: as rotas dão 404 `Este estágio não tem avaliação.`

## Prazos

São calculados a partir da data de fim do estágio e terminam no fim do dia, hora de Luanda:

| Prazo | Valor (`app.avaliacao`) |
|---|---|
| Ficha da empresa | fim + 7 dias (`prazo-ficha-dias`) |
| Relatório final | fim + 15 dias (`prazo-relatorio-dias`) |
| Relatório intercalar (só se `relatorio-intercalar: true`) | meio do estágio + 7 dias |

Uma entrega depois do prazo é aceite, mas fica marcada (`foraDoPrazo` / `noPrazo: false`).

## Rotas

| Verbo | Rota | Acesso |
|---|---|---|
| GET | `/api/estagios/{id}/avaliacao` | Todos os envolvidos (cada um vê a sua parte) |
| GET | `/api/estagios/{id}/avaliacao/ficha` | Supervisor sempre; os outros depois de submetida |
| PUT | `/api/estagios/{id}/avaliacao/ficha` | SUPERVISOR |
| POST | `/api/estagios/{id}/avaliacao/ficha/submeter` | SUPERVISOR |
| POST | `/api/estagios/{id}/avaliacao/relatorio-final` (multipart, campo `ficheiro`) | ESTUDANTE |
| GET | `/api/estagios/{id}/avaliacao/relatorio-final/ficheiro` | Estudante, orientador, coordenação, ADMIN |
| POST · GET | `…/relatorio-intercalar` · `…/relatorio-intercalar/ficheiro` | Como o final (só se estiver ativo; senão 404) |
| POST | `…/relatorio-intercalar/comentario` | ORIENTADOR |
| PUT | `/api/estagios/{id}/avaliacao/classificacao` | ORIENTADOR |
| POST | `/api/estagios/{id}/avaliacao/fechar` | ORIENTADOR |
| POST | `/api/estagios/{id}/avaliacao/reabrir` | INSTITUICAO |
| GET | `/api/avaliacoes?estado=&pendentes=&page=&size=` | ORIENTADOR (as suas), INSTITUICAO (da instituição), ADMIN |

---

## Ficha da empresa (supervisor)

### `GET …/avaliacao/ficha`

```json
{
  "nomeEstudante": "Ana Silva", "numeroEstudante": "INF2026A01",
  "empresa": { "id": 2, "nome": "Tech Angola" }, "tipo": "PRIVADA", "setorAtividade": "Tecnologia", "localidade": "Luanda",
  "supervisor": { "id": 12, "nome": "Carlos Supervisor" }, "horasTotal": 320.0,
  "criterios": { "DESEMPENHO": 4, "RIGOR_INICIATIVA": 4, "DOMINIO_TECNICO": 4, "TRABALHO_EQUIPA": 5,
                 "ASSIDUIDADE": 5, "PONTUALIDADE": 4, "RELACOES_HUMANAS": 3, "RESPONSABILIDADE": 4 },
  "sugestaoAssiduidade": 5, "sugestaoPontualidade": 3,
  "prova": { "diasPrevistos": 40, "diasPresentes": 38, "faltas": 2, "faltasJustificadas": 1, "atrasos": 3,
             "avisos": { "ATRASO": 3, "FORA_DO_LOCAL": 0, "…": 0 }, "horasValidadas": 320.0 },
  "atividades": { "total": 8, "validadas": 6, "rejeitadas": 1, "naoEntregues": 1, "porSubmeter": 0, "submetidas": 0,
                  "percentagemCumprida": 75.0 },
  "comentario": "Bom estagiário.", "resultado": 4.1, "submetidaEm": "…", "foraDoPrazo": false, "prazo": "2027-02-05"
}
```

- **Cabeçalho:** tal como o modelo oficial. O `horasTotal` é a soma das horas validadas.
- **Plano de atividades** (`atividades`, desde 2026-11-15): os mesmos números do resumo, como **prova** para o "desempenho" (e para o critério e) do orientador). Não entram na nota. Ver [atividades.md](atividades.md).
- **Escala:** 5 excelente, 4 muito bom, 3 bom, 2 regular, 1 insuficiente.
- **Sugestões** (a partir da presença da Fase 5A):
  - assiduidade e pontualidade de chegada, em %;
  - ≥ 95 % → 5 · ≥ 85 % → 4 · ≥ 75 % → 3 · ≥ 60 % → 2 · abaixo → 1 (`app.avaliacao.escaloes-sugestao`);
  - sem dados → `null`;
  - o supervisor aceita ou muda: **a decisão é sempre dele**.
- **Resultado:** média dos 8 critérios, com 1 casa decimal.

### `PUT …/avaliacao/ficha` — Guardar (rascunho)

```json
{ "criterios": { "DESEMPENHO": 4, "ASSIDUIDADE": 5 }, "comentario": "…",
  "dadosEmpresa": { "tipo": "PRIVADA", "setorAtividade": "Tecnologia", "localidade": "Luanda" } }
```

- **Valores parciais:** aceites, podem guardar-se aos poucos.
- **`dadosEmpresa`:** só preenche os campos que a empresa ainda não tem.
- **Depois de submetida:** a ficha ainda se pode corrigir até o orientador fechar a avaliação. A alteração fica no histórico (`FICHA_ALTERADA`).

### `POST …/avaliacao/ficha/submeter`

Exige os 8 critérios e o tipo, o setor e a localidade da empresa. **A ficha submetida pela conta do supervisor conta como assinada.** O frontend oferece uma versão para imprimir, que o estudante junta ao relatório (art. 3.º, ponto 9: "síntese avaliativa da empresa").

| Código | Mensagem |
|---|---|
| 422 | `Cada critério tem de estar entre 1 e 5.` |
| 422 | `Faltam critérios na ficha: RESPONSABILIDADE.` |
| 422 | `Faltam dados da empresa: tipo, setor ou localidade.` |
| 404 | `A ficha ainda não foi submetida.` (quem não é o supervisor, antes de submetida) |

---

## Relatórios (estudante)

`POST …/avaliacao/relatorio-final`, em multipart com o campo `ficheiro` (PDF, máximo 10 MB). Responde **201**:

```json
{ "tipo": "FINAL", "ficheiro": { "id": 33, "nomeOriginal": "relatorio.pdf", "tamanhoBytes": 812345 },
  "entregueEm": "…", "noPrazo": true, "prazo": "2027-02-13", "comentarioOrientador": null }
```

- **Substituir:** pode enviar outra vez até o orientador começar a classificar. Depois disso dá 422 `O relatório já está a ser classificado.`
- **Quem o vê:** o relatório é académico, por isso **o supervisor e a empresa não o veem** (404 `Relatório não encontrado.`).
- **Estrutura recomendada** (art. 3.º): capa, agradecimentos (opcional), índice, introdução, desenvolvimento, conclusões, sugestões (opcional), síntese avaliativa da empresa, referências e anexos. O frontend mostra-a como lista de verificação.
- **Relatório intercalar:** desligado por omissão, porque o regulamento não o prevê. Com `app.avaliacao.relatorio-intercalar: true`:
  - o estudante entrega-o durante o estágio;
  - o orientador comenta-o (`POST …/relatorio-intercalar/comentario`, com `{ "comentario": "…" }`), sem nota;
  - depois do comentário já não se substitui.

---

## Classificação e fecho (orientador)

### `PUT …/avaliacao/classificacao`

```json
{ "criterios": { "A": 15, "B": 14.5, "C": 16, "D": 13, "E": 17, "F": 15, "G": 12 },
  "comentarios": { "D": "Enquadramento teórico curto." },
  "parecer": "…" }
```

| Critério | Art. 5.º |
|---|---|
| A | Clareza e correção da linguagem |
| B | Cumprimento do regulamento |
| C | Encadeamento lógico das ideias |
| D | Enquadramento teórico das atividades |
| E | Descrição detalhada das atividades |
| F | Qualidade das conclusões |
| G | Apresentação da bibliografia |
| **H** | **Critério avaliativo da entidade estagiária = resultado da ficha × 4** (automático) |

- **Notas:** de 0 a 20, em meios valores; aceita valores parciais e pode guardar várias vezes.
- **Só com o relatório entregue:** as notas só se dão **depois de o estudante entregar o relatório final**. O parecer pode ir sendo escrito antes.
- **Erros:**
  - 422 `Cada critério tem de ser de 0 a 20, em meios valores.`
  - 422 `O relatório final ainda não foi entregue.`

### `POST …/avaliacao/fechar`

O corpo é opcional: `{ "semFicha": true, "semRelatorio": true }`, que só conta depois dos prazos. As regras verificam-se **por esta ordem**:

| # | Regra | Resposta |
|---|---|---|
| 1 | Há registos submetidos ou em aberto | 422 `Há N registos por decidir.` |
| 2 | Ficha não submetida | 422 `A ficha da empresa ainda não foi submetida.` Depois do prazo, com `semFicha`, fecha **sem h)**, com os pesos reajustados (`semFicha: true`). **No estágio externo esta regra não existe:** fecha sempre sem h) |
| 3 | Relatório final não entregue | 422 `O relatório final ainda não foi entregue.` Depois do prazo, com `semRelatorio`, fecha como **`REPROVADO`**, `Relatório não entregue.`, sem nota |
| 4 | Critérios de a) a g) em falta | 422 `Faltam critérios por classificar: B, D.` |
| 5 | Parecer com menos de 20 caracteres | 422 `O parecer é obrigatório.` |
| 6 | Horas validadas abaixo de 80 | Fecha com a nota, mas **`REPROVADO`** com `Horas insuficientes (72,5 de 80).` |

**Nota final** = média pesada dos 8 critérios (pesos iguais por omissão, `app.avaliacao.pesos`), com 1 casa decimal e arredondada a meio para cima. **Aprovado** se for ≥ 10 (`app.avaliacao.nota-aprovacao`).

Por exemplo, a) a g) = 14 e a ficha = 4,0 (h = 16) dão (7 × 14 + 16) ÷ 8 = 14,25, ou seja, **14,3 — APROVADO**.

Depois de fechada, a avaliação **não se altera** (422 `A avaliação está fechada.`).

### `POST …/avaliacao/reabrir` (coordenação)

- **Corpo:** `{ "motivo": "…10 a 1000…" }`.
- **Efeito:** a avaliação passa a `REABERTA`. Os critérios e o parecer voltam a ser editáveis e fecha-se outra vez com `fechar`.
- **Erro:** fora de `FECHADA` dá 422 `Só é possível reabrir uma avaliação fechada.`

---

## `GET …/avaliacao` — o que cada um vê

| Quem | Vê |
|---|---|
| Orientador, coordenação, ADMIN | Tudo: prazos, ficha submetida?, relatórios, critérios, h, nota, resultado, parecer, histórico e **`notaPrevista`** (abaixo) |
| Estudante | Prazos e relatórios. Os critérios, a nota, o resultado, o parecer e o histórico **só depois de `FECHADA`** |
| Supervisor, empresa | Prazos e se a ficha foi submetida. **Nunca** a nota nem os relatórios |

`GET /api/avaliacoes?pendentes=true` lista as avaliações por fechar que já têm a ficha e o relatório, ou cujo prazo do relatório já passou.

**`notaPrevista`** (só para o orientador, a coordenação e o ADMIN, com a avaliação por fechar): a nota que o fecho daria agora, com os pesos configurados (`app.avaliacao.pesos`). Vem `null` enquanto faltar algum critério a)–g), ou a ficha antes do prazo dela (depois do prazo, conta sem h), como no fecho com `semFicha`).

## Como testar (resumo)

1. Concluir um estágio com 80 h validadas.
2. **Supervisor:** `GET`/`PUT` da ficha, depois `submeter`.
3. **Estudante:** enviar o relatório final.
4. **Orientador:** `PUT classificacao` (A–G + parecer), depois `fechar`.
5. **Estudante:** `GET …/avaliacao` mostra a nota.

O percurso completo está em `scripts/e2e-fase5b.sh`.

## Estágio externo — sem ficha da empresa (2026-12-16)

Nos estágios externos (acompanhados ou registados já terminados) **não há ficha da empresa**: o estudante não envia o PDF assinado e o orientador não transcreve notas. A nota sai **só dos critérios a) a g)**, com os pesos deles — a mesma conta de "fechar sem a ficha".

- `PUT …/ficha` e `POST …/ficha/submeter` → **422** `Nos estágios externos não há ficha da empresa.`; `POST …/ficha/ficheiro` → **404** `Ficha não encontrada.` (a rota já não serve nenhum estágio).
- `POST …/fechar`: fecha sem h) sem precisar de `semFicha` nem de esperar pelo prazo; a avaliação fica com `semFicha: true`. Uma ficha submetida antes desta mudança **não conta**.
- `GET …/avaliacao`: `prazoFicha` a `null`, `h` a `null`, `semFicha: true` enquanto aberta; `notaPrevista` sai sem h) logo que a) a g) estejam classificados.
- Pendentes (`?pendentes=true`): basta o relatório entregue.
- Os PDFs enviados antes continuam a abrir-se em `GET …/ficha/ficheiro`.

## Estágio sem acompanhamento

Para o estágio externo **já concluído** (ver [estagios-externos.md](estagios-externos.md#estágio-já-concluído-2026-11-21)):

- **Sem prazos:** `prazoFicha`, `prazoRelatorio` e `prazoIntercalar` vêm a `null`, nada fica fora do prazo e `semFicha`/`semRelatorio` no fecho não contam. A resposta traz `semAcompanhamento: true`.
- **Ficha:** a ficha anexada ao relatório final serve de prova das horas declaradas (a coordenação confirma-a ao validar o pedido); **não entra na nota** (ver acima).
- **Fecho:** as horas são as declaradas (`horasDeclaradas`), não as validadas no diário.
- **Pendentes:** a avaliação aparece em `?pendentes=true` logo que o relatório esteja entregue e não devolvido.
- **Relatório:** o estudante **não o troca** por iniciativa própria (422 `O relatório só se substitui quando o orientador o devolver.`). O relatório do pedido nunca se apaga; as versões intermédias (entre devoluções) apagam-se quando chega a seguinte. O relatório intercalar não existe aqui (404).
- **Listas** (`GET /api/estagios/acompanhamento`): `semAcompanhamento`, `horasDeclaradas` e `relatorioDevolvido`; `prazoFicha` a `null`.

### `POST …/avaliacao/relatorio-final/devolver` (ORIENTADOR)

`{ "motivo": "…10 a 500…" }` — quando o relatório está incompleto ou ilegível. Só num estágio sem acompanhamento (senão 404 `Relatório não encontrado.`), com a avaliação aberta e o relatório ainda não devolvido; senão 422 `Já não é possível devolver o relatório.`

- O relatório traz `devolvidoEm` e `motivoDevolucao`; histórico `RELATORIO_DEVOLVIDO`; o estudante recebe `RELATORIO_DEVOLVIDO` (★) com o motivo.
- Enquanto estiver devolvido, a ficha, a classificação e o fecho dão 422 `O relatório foi devolvido; aguarde a nova versão.`
- O estudante envia a nova versão em `POST …/relatorio-final`: a devolução limpa-se, histórico `RELATORIO_REENVIADO`, o orientador recebe `RELATORIO_REENVIADO` (★). Pode haver várias devoluções.
