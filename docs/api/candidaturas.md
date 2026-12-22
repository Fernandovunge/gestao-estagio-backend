# Candidaturas — `/api/candidaturas`

O estudante candidata-se a uma vaga e a empresa conduz a seleção: triagem → entrevista → oferta com prazo. O processo termina quando o estudante **confirma** a oferta.

**Candidatura aprovada não é estágio efetivado.** Há três momentos diferentes:

1. **APROVADA:** a empresa quer o estudante.
2. **CONFIRMADA:** o estudante aceita a oferta.
3. **Estágio efetivado:** na Fase 4, quando há documentos validados, orientador atribuído, supervisor e datas.

## Resumo das rotas

| Método | Rota | Acesso | Para quê |
|---|---|---|---|
| POST | `/api/vagas/{vagaId}/candidaturas` | ESTUDANTE | Candidatar-se |
| GET | `/api/candidaturas/minhas?estado=` | ESTUDANTE | As minhas candidaturas |
| POST | `/api/candidaturas/{id}/confirmar` | ESTUDANTE | Aceitar a oferta |
| POST | `/api/candidaturas/{id}/recusar` | ESTUDANTE | Recusar a oferta |
| POST | `/api/candidaturas/{id}/desistir` | ESTUDANTE | Desistir (antes da oferta) |
| GET | `/api/candidaturas/empresa?vagaId=&estado=&ordenar=` | EMPRESA | Candidaturas às minhas vagas (`ordenar=compatibilidade`: da mais compatível para a menos; quem não cumpre os requisitos obrigatórios no fim) |
| PUT | `/api/candidaturas/{id}/entrevista` | EMPRESA | Marcar ou reagendar a entrevista |
| POST | `/api/candidaturas/{id}/nao-selecionar` | EMPRESA | Rejeitar na triagem |
| POST | `/api/candidaturas/{id}/reprovar` | EMPRESA | Reprovar depois da entrevista |
| POST | `/api/candidaturas/{id}/aprovar` | EMPRESA | Fazer a oferta (com prazo) |
| GET | `/api/candidaturas/{id}/candidato` | EMPRESA | Perfil do candidato |
| GET | `/api/candidaturas/{id}/candidato/cv` | EMPRESA | CV do candidato (PDF) |
| GET | `/api/candidaturas/{id}/candidato/documentos` | EMPRESA | Documentos visíveis para a empresa |
| GET | `/api/candidaturas/{id}/candidato/documentos/{documentoId}/ficheiro` | EMPRESA | PDF de um desses documentos |
| GET | `/api/candidaturas?estado=&vagaId=&estudanteId=&cursoId=&de=&ate=` | ADMIN, INSTITUICAO, ORIENTADOR | Todas as candidaturas da instituição — filtros [abaixo](#lista-da-instituição--get-apicandidaturas) |
| GET | `/api/candidaturas/{id}` | estudante dono, empresa da vaga, ADMIN, INSTITUICAO, ORIENTADOR | Detalhe |
| GET | `/api/candidaturas/{id}/historico` | idem | Histórico de estados |
| GET | `/api/candidaturas/{id}/compatibilidade` | idem | Detalhe da compatibilidade — ver [ia.md](ia.md) |

### Lista da instituição — `GET /api/candidaturas`

É a lista que os números das candidaturas do painel da coordenação abrem (página **Candidaturas** da coordenação). Todos os filtros são opcionais; 20 por página, as mais recentes primeiro.

| Parâmetro | Efeito |
|---|---|
| `estado` | Um ou mais estados, repetindo o parâmetro (`?estado=SUBMETIDA&estado=EM_ENTREVISTA`). Sem `estado` = todos. |
| `cursoId` | Só as dos estudantes deste curso. |
| `de`, `ate` | Dias (`2026-09-15`), os dois incluídos, no fuso de Luanda: só as **submetidas** nesse período. O painel envia o início e o fim do ano letivo, para a lista mostrar exatamente as que contou. |
| `vagaId`, `estudanteId` | Só as desta vaga / deste estudante. |

Exemplo (o número «Em entrevista» do curso 3): `GET /api/candidaturas?estado=EM_ENTREVISTA&cursoId=3&de=2026-09-15&ate=2027-07-31`

Quem não tem acesso a uma candidatura recebe **404** "Candidatura não encontrada.", para não revelar que ela existe.

## Estados

```mermaid
stateDiagram-v2
    [*] --> SUBMETIDA: estudante candidata-se
    SUBMETIDA --> EM_ENTREVISTA: empresa marca a entrevista
    SUBMETIDA --> NAO_SELECIONADA: empresa rejeita na triagem
    EM_ENTREVISTA --> APROVADA: empresa aprova (com prazo)
    EM_ENTREVISTA --> REPROVADA: empresa reprova
    APROVADA --> CONFIRMADA: estudante confirma (dentro do prazo)
    APROVADA --> RECUSADA: estudante recusa
    APROVADA --> EXPIRADA: sistema (prazo terminou)
    SUBMETIDA --> DESISTIU: estudante
    EM_ENTREVISTA --> DESISTIU: estudante
    SUBMETIDA --> RETIRADA: sistema (confirmou outra)
    EM_ENTREVISTA --> RETIRADA: sistema
    APROVADA --> RETIRADA: sistema
    SUBMETIDA --> ENCERRADA: sistema (vaga preenchida/encerrada)
    EM_ENTREVISTA --> ENCERRADA: sistema
    APROVADA --> ENCERRADA: sistema
```

- **Ativas** (contam para o limite): `SUBMETIDA`, `EM_ENTREVISTA`, `APROVADA`.
- Qualquer outra transição dá **422** `Não é possível <ação> uma candidatura no estado <ESTADO>.`

## Formato de uma candidatura

```json
{
  "id": 1,
  "vaga": { "id": 5, "titulo": "Backend Java", "empresaId": 3, "nomeEmpresa": "Tech Angola" },
  "estudante": { "id": 10, "nomeCompleto": "Ana Estudante", "numeroEstudante": "INF2026A01", "cursoNome": "Engenharia Informática" },
  "estado": "APROVADA",
  "mensagem": "Tenho interesse nesta vaga.",
  "submetidaEm": "2026-10-27T09:00:00Z",
  "atualizadaEm": "2026-10-28T15:30:00Z",
  "prazoResposta": "2026-11-02T22:59:59Z",
  "entrevista": { "dataHora": "2026-10-28T09:00:00Z", "formato": "ONLINE", "local": null, "link": "https://meet.x/abc", "notas": "Traga o BI." },
  "observacoesInternas": "Muito boa entrevista.",
  "compatibilidade": null,
  "elegivel": true,
  "estagioInterrompido": false,
  "motivoInterrupcao": null,
  "interrompidoEm": null
}
```

- `observacoesInternas` vem **sempre `null` para o estudante**.
- `compatibilidade` (0–100, 2 casas) é calculada ao candidatar-se se a IA já processou o perfil e a vaga;
  senão fica `null` e é preenchida em segundo plano. É atualizada enquanto a candidatura estiver ativa.
  Detalhe em [`GET /api/candidaturas/{id}/compatibilidade`](ia.md).
- `elegivel` (2026-12-10): o estudante cumpre os requisitos obrigatórios da vaga. Passa a `false` se a empresa mudar
  os requisitos depois; a candidatura mantém-se, mas fica no fim da ordenação. `null` = ainda não recalculada.
- `prazoResposta` é o fim desse dia em Luanda (23:59:59), mostrado em UTC.
- `estagioInterrompido`, `motivoInterrupcao` e `interrompidoEm` (`"2026-11-16"`), **só para o estudante** e só numa
  `CONFIRMADA`: o estágio que nasceu dela foi interrompido. A candidatura fica `CONFIRMADA` no histórico (o lugar da
  vaga continua ocupado), mas para o estudante terminou e pode candidatar-se e aceitar outra oferta. Para a empresa
  e a coordenação vêm sempre `false`/`null` (veem a interrupção no próprio estágio). Desde 2026-11-25.

---

## Estudante

### `POST /api/vagas/{vagaId}/candidaturas` — Candidatar-se

Corpo opcional: `{ "mensagem": "carta de motivação (até 2000 caracteres)" }`. **Resposta `201`.**

As regras são verificadas por esta ordem:

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Vaga não encontrada.` | ID inexistente |
| 422 | `A vaga não está aberta a candidaturas.` | Não publicada, empresa não aprovada/ativa, ou data-limite ultrapassada (a data-limite conta até ao fim do dia) |
| 422 | `Esta vaga já não tem lugares disponíveis.` | Ofertas por responder e confirmações já ocupam todos os lugares (2026-12-05) |
| 422 | `Já confirmou um estágio e não pode candidatar-se a outras vagas.` | Tem um estágio que **não** foi interrompido (desde a Fase 4, um estágio interrompido liberta o estudante) |
| 409 | `Já se candidatou a esta vaga.` | Já existe candidatura (qualquer estado) |
| 422 | `Atingiu o limite de 5 candidaturas ativas.` | 5 ativas (configurável em `app.candidaturas.max-ativas`) |
| 422 | `Não cumpre os requisitos obrigatórios: A vaga exige o 5.º ano; indicou o 4.º.` | Falha um requisito obrigatório da vaga (2026-12-10); os motivos vêm juntos |
| 422 | `A sua documentação não permite candidatar-se: em falta: …; rejeitados: ….` | Documentos obrigatórios em falta ou rejeitados |

### `POST /api/candidaturas/{id}/confirmar`

Só para candidaturas `APROVADA`. Ao confirmar:

1. as **outras candidaturas ativas** do estudante passam a `RETIRADA` (as empresas deixam de as ter em curso);
2. se a vaga ficou cheia, a vaga passa a `ENCERRADA` e as candidaturas ativas restantes passam a `ENCERRADA`;
3. **(Fase 4)** nasce o **estágio**, em `EM_PREPARACAO` (ver [estagios.md](estagios.md)).

| Código | Mensagem | Quando |
|---|---|---|
| 422 | `O prazo para responder a esta oferta terminou.` | Prazo ultrapassado. A candidatura fica `EXPIRADA` |
| 422 | `A vaga já foi preenchida.` | Caso raro de ofertas simultâneas. A candidatura fica `ENCERRADA` |
| 409 | `O pedido entrou em conflito com outro feito ao mesmo tempo. Tente novamente.` | O mesmo estudante confirmou duas ofertas ao mesmo tempo (por exemplo em dois separadores) |

### `POST /api/candidaturas/{id}/recusar` e `/desistir`

- **Recusar:** só em `APROVADA` → `RECUSADA`.
- **Desistir:** em `SUBMETIDA` ou `EM_ENTREVISTA` → `DESISTIU`.

---

## Empresa

### `PUT /api/candidaturas/{id}/entrevista` — Marcar ou reagendar

```json
{ "dataHora": "2026-11-05T10:00:00+01:00", "formato": "PRESENCIAL", "local": "Sede, Luanda", "notas": "Traga o BI." }
```

- Em `SUBMETIDA` marca a entrevista e a candidatura passa a `EM_ENTREVISTA`.
- Em `EM_ENTREVISTA` reagenda: substitui os dados e regista "Entrevista reagendada." no histórico.

| Código | Mensagem |
|---|---|
| 422 | `A entrevista tem de ser marcada para uma data futura.` |
| 422 | `Indique o local da entrevista presencial.` |
| 422 | `Indique um link https:// para a entrevista online.` |
| 422 | `Não é possível marcar a entrevista de uma candidatura no estado <ESTADO>.` |

### `POST /api/candidaturas/{id}/nao-selecionar` e `/reprovar`

Corpo opcional: `{ "observacoes": "nota interna (até 2000)" }`. O estudante não vê as observações.

- **Não selecionar:** só em `SUBMETIDA`.
- **Reprovar:** só em `EM_ENTREVISTA`.

### `POST /api/candidaturas/{id}/aprovar` — Fazer a oferta

```json
{ "prazoResposta": "2026-11-02", "observacoes": "Muito boa entrevista." }
```

Ambos os campos são opcionais. Sem `prazoResposta`, o prazo é hoje + 5 dias. Só funciona em `EM_ENTREVISTA`.

| Código | Mensagem | Quando |
|---|---|---|
| 422 | `O prazo de resposta deve estar entre hoje e 30 dias.` | Prazo no passado ou depois de hoje + 30 |
| 422 | `Não há lugares disponíveis nesta vaga para mais ofertas.` | Confirmadas + ofertas pendentes já ocupam todos os lugares |

Antes de contar os lugares, as ofertas desta vaga com o prazo já terminado passam logo a `EXPIRADA`, sem esperar pela tarefa de hora a hora. Assim, no fim do prazo de um candidato, a empresa pode aprovar o seguinte de imediato.

O limite de lugares garante que qualquer oferta pode mesmo ser confirmada.

### Ver o candidato

- `GET /{id}/candidato`: o perfil completo (competências, idiomas, completude, CV), **sem** a situação documental.
- `GET /{id}/candidato/cv`: o PDF do CV.
- `GET /{id}/candidato/documentos`: os documentos dos tipos marcados pela coordenação como **visíveis para a empresa**, por exemplo as declarações de frequência e de notas. Só aparecem tipos ativos e documentos já submetidos pelo estudante (`PENDENTE` ou `VALIDADO`): nunca rejeitados, nem declarações do INSUTEC ainda por confirmar ou contestadas. Cada item mostra o estado, para a empresa saber se a escola já o validou, e a `origem` (`INSTITUICAO` = emitido pelo INSUTEC, carregado pela coordenação).

```json
[ { "documentoId": 7, "tipoNome": "Declaração com notas", "estado": "VALIDADO", "submetidoEm": "2026-10-20T08:00:00Z", "origem": "INSTITUICAO" } ]
```

Pedir o ficheiro de um documento que não é visível para a empresa dá **404** "Documento não encontrado.".

---

### Ordenar por compatibilidade

`GET /api/candidaturas/empresa?vagaId=3&ordenar=compatibilidade` → da maior para a menor; as que ainda
não têm valor ficam no fim; em empate, a mais antiga primeiro. Sem `ordenar`, a ordem é a habitual
(atualizadas mais recentemente primeiro). Outro valor → 400 `Ordenação inválida. Utilize compatibilidade.`

## Histórico — `GET /api/candidaturas/{id}/historico`

```json
[
  { "estadoAnterior": null, "estadoNovo": "SUBMETIDA", "origem": "ESTUDANTE", "observacao": null, "ocorridoEm": "..." },
  { "estadoAnterior": "SUBMETIDA", "estadoNovo": "EM_ENTREVISTA", "origem": "EMPRESA", "observacao": null, "ocorridoEm": "..." },
  { "estadoAnterior": "APROVADA", "estadoNovo": "RETIRADA", "origem": "SISTEMA", "observacao": "Retirada automaticamente: o estudante confirmou outro estágio.", "ocorridoEm": "..." }
]
```

- `origem` indica quem provocou a mudança: `ESTUDANTE`, `EMPRESA` ou `SISTEMA`.
- O estudante **não vê** a observação das linhas da empresa.
- O histórico vai alimentar as notificações (Fase 6) e as métricas (Fase 7).

## Automatismos

| Quando | O que acontece |
|---|---|
| O estudante confirma uma oferta | As outras candidaturas ativas dele → `RETIRADA` |
| A vaga fica com todos os lugares confirmados | Vaga → `ENCERRADA`; candidaturas ativas restantes → `ENCERRADA` |
| A empresa encerra a vaga (`PATCH /api/vagas/{id}/encerrar`) | Candidaturas ativas → `ENCERRADA` |
| De hora a hora (`app.candidaturas.expiracao-cron`) | Ofertas `APROVADA` com prazo ultrapassado → `EXPIRADA` |

## Como testar (percurso)

O script `bash scripts/e2e-fase2.sh` faz tudo isto numa base temporária. À mão:

1. **Coordenação:** criar os tipos de documento com `"visivelParaEmpresa": true` nas declarações. **Estudante:** enviar os documentos obrigatórios.
2. **Empresa:** criar e publicar uma vaga com 1 lugar.
3. **Estudante:** `POST /api/vagas/{id}/candidaturas` → 201. Repetir o pedido → 409.
4. **Empresa:**
   - `GET /api/candidaturas/empresa` → aparece a candidatura;
   - `PUT /{id}/entrevista` com uma data futura;
   - `POST /{id}/aprovar`.
5. **Estudante:** `GET /api/candidaturas/minhas` mostra o `prazoResposta`. Depois `POST /{id}/confirmar` → `CONFIRMADA`, e a vaga fica `ENCERRADA`.

## Lista da coordenação: pesquisa, empresa, ano letivo e cartões (2026-12-22)

- `GET /api/candidaturas` (coordenação) aceita também `termo` (nome ou número do estudante, ou título da vaga; sem distinguir maiúsculas), `empresaId` (a empresa da vaga) e `anoLetivoId` (submetidas no ano letivo da instituição, em Luanda; ignorado com `de`/`ate`, que mandam).
- `GET /api/candidaturas/contagens` (ADMIN, INSTITUICAO), com os mesmos filtros menos o estado, devolve `{ "emAberto", "confirmadas", "terminadas" }`: em aberto = `SUBMETIDA`, `EM_ENTREVISTA`, `APROVADA`; confirmadas = `CONFIRMADA`; terminadas = os outros estados. Cada número é o total da lista com esses estados.
