# Fase 2 — Candidaturas

Data: 2026-10-27 · Estado: desenho aprovado em conversa, aguarda revisão desta especificação

## Objetivo

Permitir que o estudante se candidate a vagas e que a empresa conduza a seleção
(triagem → entrevista → oferta), até o estudante **confirmar** uma oferta. A
candidatura confirmada é o ponto de partida do estágio na Fase 4.

**Candidatura aprovada ≠ estágio efetivado.** Há três momentos distintos:
APROVADA (a empresa quer o estudante) → CONFIRMADA (o estudante aceita) →
estágio efetivado (Fase 4: documentos validados + orientador + supervisor e datas).

Decisões tomadas em conversa:
- A empresa conduz a triagem e a entrevista; a coordenação acompanha, sem aprovar
  passos (opção A).
- Uma entrevista por candidatura, reagendável (opção A).
- Máximo de 5 candidaturas ativas por estudante (configurável).
- Retiradas automáticas para não fazer a empresa perder tempo.
- A empresa define o prazo de resposta da oferta; o estudante vê-o na candidatura.
- A empresa pode ver os documentos dos tipos que a coordenação marcar como
  "visível para a empresa" (ex.: declaração de frequência e declaração com notas).

## Fora do âmbito

Notificações (Fase 6 — esta fase grava o histórico que as alimentará), cálculo de
compatibilidade (Fase 3 — o campo existe, vazio), criação do estágio (Fase 4),
efeitos de desativar uma empresa ou um estudante sobre as candidaturas em curso.

## 1. Estados e transições

| Estado | Ativa? | Origem | De onde |
|---|---|---|---|
| `SUBMETIDA` | sim | Estudante candidata-se | — |
| `EM_ENTREVISTA` | sim | Empresa marca a entrevista | SUBMETIDA |
| `APROVADA` | sim | Empresa aprova depois da entrevista | EM_ENTREVISTA |
| `CONFIRMADA` | — | Estudante aceita a oferta, dentro do prazo | APROVADA |
| `NAO_SELECIONADA` | não | Empresa, na triagem | SUBMETIDA |
| `REPROVADA` | não | Empresa, depois da entrevista | EM_ENTREVISTA |
| `RECUSADA` | não | Estudante recusa a oferta | APROVADA |
| `DESISTIU` | não | Estudante desiste | SUBMETIDA, EM_ENTREVISTA |
| `EXPIRADA` | não | Sistema: prazo da oferta ultrapassado | APROVADA |
| `RETIRADA` | não | Sistema: o estudante confirmou outra candidatura | SUBMETIDA, EM_ENTREVISTA, APROVADA |
| `ENCERRADA` | não | Sistema: vaga preenchida ou encerrada pela empresa | SUBMETIDA, EM_ENTREVISTA, APROVADA |

"Ativa" = SUBMETIDA, EM_ENTREVISTA ou APROVADA (conta para o limite de 5).
CONFIRMADA não conta para o limite, mas impede novas candidaturas.

Qualquer transição não listada → 422 `"Não é possível <ação> uma candidatura no estado <ESTADO>."`

## 2. Regras

### Candidatar-se (`SUBMETIDA`)
Todas têm de ser verdade; a primeira que falhar define o erro (422, salvo indicação):
1. Vaga `PUBLICADA`, de empresa aprovada e ativa, e `dataLimiteCandidatura` ≥ hoje
   (fuso `Africa/Luanda`) → senão `"A vaga não está aberta a candidaturas."`
2. Estudante sem candidatura `CONFIRMADA` → `"Já confirmou um estágio e não pode candidatar-se a outras vagas."`
3. Sem candidatura anterior à mesma vaga (qualquer estado) → **409** `"Já se candidatou a esta vaga."`
4. Menos de `app.candidaturas.max-ativas` (padrão 5) ativas → `"Atingiu o limite de 5 candidaturas ativas."`
5. `DocumentacaoService.situacao(estudanteId).podeCandidatar()` → `"A sua documentação não permite candidatar-se: <obrigatórios em falta / rejeitados>."`

Campo opcional `mensagem` (carta de motivação), até 2000 caracteres.

### Entrevista
- Marcar: só em `SUBMETIDA` → passa a `EM_ENTREVISTA`. Reagendar: só em `EM_ENTREVISTA`
  (substitui os dados; regista no histórico).
- Campos: `dataHora` (futura → senão 422 `"A entrevista tem de ser marcada para uma data futura."`),
  `formato` `PRESENCIAL` (exige `local`) ou `ONLINE` (exige `link` a começar por `https://`),
  `notas` para o estudante (até 1000).

### Decisões da empresa
- `nao-selecionar` (SUBMETIDA), `reprovar` (EM_ENTREVISTA), `aprovar` (EM_ENTREVISTA).
- Todas aceitam `observacoes` internas (até 2000), que o **estudante nunca vê**. Cada
  decisão grava as suas observações na linha de histórico; `candidatura.observacoes_internas`
  guarda as da última decisão (para mostrar na lista sem ler o histórico).
- **Aprovar só se houver lugar:** `confirmadas + aprovadas_pendentes < numeroVagas`,
  senão 422 `"Não há lugares disponíveis nesta vaga para mais ofertas."` (garante que
  qualquer oferta pode ser confirmada).
- **Prazo de resposta:** `prazoResposta` (data, opcional). Omitido → hoje + 5 dias.
  Tem de estar entre hoje e hoje + 30 dias, senão 422
  `"O prazo de resposta deve estar entre hoje e 30 dias."`. Guardado como o fim desse
  dia em `Africa/Luanda` (23:59:59).

### Respostas do estudante
- `confirmar` (APROVADA): se o prazo já passou → a candidatura passa a `EXPIRADA` e
  responde 422 `"O prazo para responder a esta oferta terminou."`. Caso contrário:
  1. a candidatura passa a `CONFIRMADA`;
  2. todas as outras candidaturas ativas do estudante → `RETIRADA`;
  3. se `confirmadas == numeroVagas` → a vaga passa a `ENCERRADA` e as candidaturas
     ativas restantes dessa vaga → `ENCERRADA`.
  A vaga é bloqueada (`PESSIMISTIC_WRITE`) durante a confirmação, para não se
  ultrapassarem os lugares com pedidos simultâneos.
- `recusar` (APROVADA) → `RECUSADA`. `desistir` (SUBMETIDA, EM_ENTREVISTA) → `DESISTIU`.

### Automáticas
- **Expiração:** tarefa agendada (`app.candidaturas.expiracao-cron`, padrão de hora a
  hora) passa a `EXPIRADA` as `APROVADA` com prazo ultrapassado. A confirmação também
  verifica (secção acima), por isso o resultado não depende do horário da tarefa.
- **Vaga encerrada pela empresa** (`PATCH /api/vagas/{id}/encerrar`, já existente):
  as candidaturas ativas dessa vaga → `ENCERRADA`.

### Histórico
Cada transição grava uma linha: estado anterior, estado novo, autor (null = sistema),
origem (`ESTUDANTE`, `EMPRESA`, `SISTEMA`), observação, data. Reagendar a entrevista
grava uma linha com o mesmo estado e a observação "Entrevista reagendada.".
É a fonte dos eventos da Fase 6 e das métricas da Fase 7.
Para o **estudante**, a observação das linhas de origem `EMPRESA` é omitida (são internas);
as de origem `ESTUDANTE` e `SISTEMA` são mostradas.

### Concorrência
`candidatura` tem `@Version`; conflito → 409 (handler existente).

## 3. Quem vê o quê

| Quem | O que vê |
|---|---|
| Estudante | As suas candidaturas: vaga, empresa, estado, mensagem, entrevista (data, formato, local/link, notas), prazo da oferta, histórico **sem** observações internas |
| Empresa | Candidaturas às **suas** vagas (outras → 404): tudo, incluindo observações internas; o perfil do candidato (`PerfilEstudanteResponse` **sem** `documentacao`), o CV e os documentos visíveis para a empresa (secção 3.1) |
| INSTITUICAO, ADMIN | Todas as candidaturas de estudantes da sua instituição, com observações internas |
| ORIENTADOR | Igual à coordenação, só leitura (a atribuição a estudantes entra na Fase 4) |

### 3.1 Documentos visíveis para a empresa

- Novo campo em `tipo_documento`: `visivel_para_empresa` (boolean, padrão `false`),
  definido pela coordenação no `POST`/`PUT /api/tipos-documento` (`visivelParaEmpresa`,
  opcional; omitido no `PUT` mantém o valor atual).
- A empresa vê, de cada candidato às suas vagas, os documentos cujo tipo está **ativo e
  visível para a empresa** e cujo estado é `PENDENTE` ou `VALIDADO` (os rejeitados nunca
  aparecem). Cada documento mostra o estado, para a empresa saber se já foi validado
  pela escola.
- Tipos não marcados (ex.: BI) continuam privados entre o estudante e a escola.

## 4. Modelo de dados (migration `V12__candidaturas.sql`)

```
candidatura           id, vaga_id FK, estudante_id FK (estudante.usuario_id),
                      estado varchar(20) CHECK (11 estados), mensagem text null,
                      submetida_em, atualizada_em,
                      prazo_resposta timestamptz null,
                      observacoes_internas text null,
                      compatibilidade numeric(5,2) null   -- Fase 3
                      versao bigint not null default 0
                      UNIQUE (vaga_id, estudante_id)
                      índices: (estudante_id, estado), (vaga_id, estado), (estado, prazo_resposta)
                      índice único parcial: (estudante_id) WHERE estado = 'CONFIRMADA'

entrevista            candidatura_id PK/FK (ON DELETE CASCADE), data_hora timestamptz,
                      formato varchar(20) CHECK (PRESENCIAL, ONLINE),
                      local varchar(255) null, link varchar(500) null,
                      notas varchar(1000) null, atualizada_em

historico_candidatura id, candidatura_id FK (CASCADE), estado_anterior varchar(20) null,
                      estado_novo varchar(20), autor_usuario_id FK null (SET NULL),
                      origem varchar(20) CHECK (ESTUDANTE, EMPRESA, SISTEMA),
                      observacao varchar(2000) null, ocorrido_em
                      índice: (candidatura_id, ocorrido_em)

tipo_documento (+)    visivel_para_empresa boolean not null default false
```

## 5. Endpoints

Todos com JWT e senha já trocada.

### Estudante
| Método | Rota | Descrição |
|---|---|---|
| POST | `/api/vagas/{vagaId}/candidaturas` | Candidatar-se. Corpo `{ "mensagem": "..." }` (opcional) → 201 |
| GET | `/api/candidaturas/minhas?estado=` | As suas candidaturas (paginado, mais recentes primeiro) |
| POST | `/api/candidaturas/{id}/confirmar` · `/recusar` · `/desistir` | Respostas |

### Empresa
| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/candidaturas/empresa?vagaId=&estado=` | Candidaturas às suas vagas (paginado) |
| PUT | `/api/candidaturas/{id}/entrevista` | Marcar ou reagendar `{dataHora, formato, local, link, notas}` |
| POST | `/api/candidaturas/{id}/nao-selecionar` · `/reprovar` | `{ "observacoes": "..." }` (opcional) |
| POST | `/api/candidaturas/{id}/aprovar` | `{ "prazoResposta": "2026-11-05", "observacoes": "..." }` (ambos opcionais) |
| GET | `/api/candidaturas/{id}/candidato` | Perfil do estudante (sem documentação) |
| GET | `/api/candidaturas/{id}/candidato/cv` | CV do estudante (PDF) |
| GET | `/api/candidaturas/{id}/candidato/documentos` | Documentos visíveis para a empresa: `[{documentoId, tipoNome, estado, submetidoEm}]` |
| GET | `/api/candidaturas/{id}/candidato/documentos/{documentoId}/ficheiro` | O PDF (só se o documento for visível para a empresa; senão 404) |

### Comuns / coordenação
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| GET | `/api/candidaturas/{id}` | estudante dono, empresa da vaga, INSTITUICAO, ADMIN, ORIENTADOR | Detalhe (observações internas só para não-estudantes) |
| GET | `/api/candidaturas/{id}/historico` | idem | Histórico (observações internas omitidas para o estudante) |
| GET | `/api/candidaturas?estado=&vagaId=&estudanteId=` | INSTITUICAO, ADMIN, ORIENTADOR | Todas as da instituição (paginado) |

Resposta `CandidaturaResponse`: `id`, `vaga {id, titulo, empresaId, nomeEmpresa}`,
`estudante {id, nomeCompleto, numeroEstudante, cursoNome}`, `estado`, `mensagem`,
`submetidaEm`, `atualizadaEm`, `prazoResposta`, `entrevista {dataHora, formato, local,
link, notas}` (null se não há), `observacoesInternas` (null para o estudante),
`compatibilidade` (null até à Fase 3).

## 6. Alterações a código existente

- `VagaService.encerrarVaga` chama o encerramento das candidaturas ativas.
- `TipoDocumento`: campo `visivelParaEmpresa`; `TipoDocumentoRequest`/`Response` com
  `visivelParaEmpresa` (a documentação de `tipos-documento` é atualizada).
- Fila de documentos (`DocumentoEstudanteRepository.fila`): primeiro os estudantes com
  candidatura `APROVADA` ou `CONFIRMADA`, depois por `submetidoEm`.
- `@EnableScheduling` numa classe de configuração.
- `application.yaml`: `app.candidaturas.max-ativas: 5`, `prazo-resposta-padrao-dias: 5`,
  `prazo-resposta-maximo-dias: 30`, `expiracao-cron: "0 0 * * * *"`.

## 7. Organização do código

Módulo novo `candidaturas/` (`entity`, `repository`, `service`, `controller`, `dto`):
- `Candidatura`, `Entrevista`, `HistoricoCandidatura`, enums `EstadoCandidatura`,
  `FormatoEntrevista`, `OrigemTransicao`.
- `CandidaturaService` (candidatar, respostas do estudante), `SelecaoService`
  (ações da empresa), `ConsultaCandidaturaService` (listagens e detalhe com regras de
  visibilidade), `EncerramentoCandidaturas` (retiradas, vaga preenchida/encerrada,
  expiração — chamado pelos outros e pela tarefa agendada), `ExpiracaoOfertasJob`.
- Transições centralizadas num método `Candidatura.mudarPara(EstadoCandidatura, ...)`
  que valida a transição e devolve a linha de histórico.

## 8. Erros

Os do `ErroApiHandler` atual: 400 validação, 403 papel, 404 não existe / não é teu,
409 duplicado ou conflito de versão, 422 regra de negócio.

## 9. Testes

- Unitários: matriz de transições (todas as válidas passam, todas as inválidas → 422),
  cada regra de candidatura (vaga fechada, confirmada, duplicada, limite 5, documentação),
  entrevista (data passada, formato sem local/link), aprovar sem lugares, prazo
  padrão/fora dos limites, confirmação com retiradas e vaga preenchida, expiração,
  visibilidade das observações internas, documentos visíveis para a empresa (tipo não
  visível, tipo inativo e documento rejeitado não aparecem; ficheiro de documento não
  visível → 404).
- `scripts/e2e-fase2.sh` (base temporária): estudante candidata-se a 2 vagas → limite e
  duplicado → empresa marca, reagenda e aprova com prazo → outra empresa aprova também →
  estudante confirma uma → a outra fica `RETIRADA` → vaga com 1 lugar fica `ENCERRADA`
  e o outro candidato `ENCERRADA` → empresa vê a declaração de notas (tipo visível) e não
vê um tipo privado → oferta com prazo forçado no passado (via SQL) dá 422
  e fica `EXPIRADA` → visibilidade (empresa de fora 404, estudante sem observações).
