# Documentos institucionais, calendário e painel da coordenação (backend)

**Data:** 2026-10-30 · **Estado:** proposto (desenho aprovado em conversa) · **Frontend:** `../gestao-estagios-fd/docs/superpowers/specs/2026-10-30-fase3a-coordenacao-design.md`

## Alteração de 2026-11-01 (decisão do utilizador)

As declarações do INSUTEC passam a ser **enviadas pelo estudante, sem validação**; a empresa vê-as com o rótulo "Emitido pelo INSUTEC". Saem: os estados `POR_CONFIRMAR`/`CONTESTADO`, o carregamento pela coordenação (um a um e em lote), confirmar/relatar, o histórico (`documento_ocorrencia`) e os números `inconsistencias`/`declaracoesPorCarregar` do painel. Ficam: `origem` (rótulo), `exige_validacao`, `DISPENSADA`, o ano letivo e o painel. As secções 2, 2.1, 3 (porConfirmar) e 4 abaixo descrevem a versão anterior e já não se aplicam; ver `docs/api/documentos.md` (Parte 4).

## Objetivo

Preparar o backend para a área da coordenação no frontend (Fase 3, entrega A):

1. **Declarações emitidas pelo INSUTEC:** a coordenação carrega o PDF que a secretaria emitiu e o estudante só o confirma (ou relata uma inconsistência). Deixa de haver validação de um documento que a própria instituição emitiu.
2. **Validação por tipo de documento:** o BI (enviado pelo estudante) conta logo como entregue; só a carta de recomendação passa pela fila de validação.
3. **Calendário do ano letivo:** etapas com datas, para o painel saber em que etapa estamos.
4. **Resumo do painel da coordenação:** todos os números do painel num só pedido.

## Fora do âmbito

- O calendário **não bloqueia** nada nesta fase (por exemplo, não impede candidaturas fora da etapa). Só informa o painel. Bloquear por etapa fica como melhoria.
- Emissão das declarações pelo próprio sistema (com código de verificação): ideia futura.
- Painel do ADMIN, empresas e estágios no frontend: entregas B e C.

## 1. Tipo de documento: origem e validação

Dois campos novos em `tipo_documento`:

| Campo | Valores | Significado |
|---|---|---|
| `origem` | `ESTUDANTE` (por omissão) · `INSTITUICAO` | Quem fornece o ficheiro |
| `exige_validacao` | `true` (por omissão) · `false` | Só para origem `ESTUDANTE`: se a coordenação tem de validar |

- Migração **V17**: os tipos existentes ficam `ESTUDANTE` com `exige_validacao = true` (comportamento atual).
- Para `INSTITUICAO`, `exige_validacao` é ignorado (guarda-se `false`).
- `POST/PUT /api/tipos-documento` aceitam os dois campos; a resposta devolve-os.
- Mudar a `origem` de um tipo que já tem documentos: **422** `Não é possível mudar a origem de um tipo que já tem documentos.`

## 2. Estados do documento

Dois estados novos em `EstadoDocumento`: `POR_CONFIRMAR` e `CONTESTADO`. Um valor novo em `OrigemValidacao`: `DISPENSADA` (além de `MANUAL` e `AUTOMATICA`) e outro: `ESTUDANTE` (confirmação de documento institucional).

| Tipo | Quem envia | Estado ao enviar | Como chega a `VALIDADO` |
|---|---|---|---|
| `ESTUDANTE`, exige validação | Estudante | `PENDENTE` | Coordenação valida (como hoje); pode rejeitar |
| `ESTUDANTE`, sem validação | Estudante | `VALIDADO` (`origemValidacao = DISPENSADA`) | Logo |
| `INSTITUICAO` | Coordenação | `POR_CONFIRMAR` | Estudante confirma (`origemValidacao = ESTUDANTE`) |

**Documento institucional**

- `POR_CONFIRMAR` → estudante **confirma** → `VALIDADO` (grava `validadoEm` e quem confirmou).
- `POR_CONFIRMAR` → estudante **relata inconsistência** com mensagem (1–1000 caracteres) → `CONTESTADO` (grava a mensagem e a data).
- A coordenação **substitui** o PDF (em qualquer estado) → `POR_CONFIRMAR`; a mensagem anterior fica no histórico do documento (ver 2.1).
- O estudante **nunca** envia, substitui nem apaga um documento institucional: **422** `Este documento é emitido pelo INSUTEC e só a coordenação o pode alterar.`
- Confirmar ou relatar fora de `POR_CONFIRMAR`: **422** `Este documento não está à espera da sua confirmação.`

**Documento do estudante sem validação**

- Fica `VALIDADO` ao enviar. Ao contrário dos validados pela coordenação, o estudante **pode substituí-lo ou apagá-lo**, exceto se já tiver um estágio que não esteja interrompido: **422** `Já tem um estágio; contacte a coordenação para alterar este documento.`
- Não entra na fila de validação.

### 2.1 Histórico das inconsistências

Tabela nova `documento_ocorrencia` (documento, tipo `CARREGADO` · `CONFIRMADO` · `CONTESTADO` · `SUBSTITUIDO`, mensagem, autor, data). Serve para a coordenação ver o que o estudante relatou e o que foi feito. É devolvida no detalhe do documento para a coordenação.

## 3. Situação documental (regras da candidatura e do estágio)

`DocumentacaoService.situacao` passa a considerar:

- **Entregue** (conta para "pode candidatar-se"): `PENDENTE`, `VALIDADO`.
- `POR_CONFIRMAR` e `CONTESTADO` de um obrigatório **não** contam como entregues (o estudante ainda não submeteu). Aparecem numa lista nova `porConfirmar` (nomes dos tipos) da `SituacaoDocumental`.
- **Validados** (para começar o estágio): todos os obrigatórios em `VALIDADO`, qualquer que seja a `origemValidacao`.
- `REJEITADO` continua a bloquear a candidatura.

A mensagem de erro da candidatura passa a incluir `por confirmar: …` quando aplicável.

## 4. Rotas novas

### Coordenação (INSTITUICAO, ADMIN)

| Verbo | Rota | Para quê |
|---|---|---|
| POST | `/api/estudantes/{id}/documentos/{tipoId}` | Carregar o PDF de um tipo `INSTITUICAO` para um estudante (multipart `ficheiro`) |
| POST | `/api/tipos-documento/{tipoId}/carregamento?simular=true\|false` | Vários PDFs (multipart `ficheiros`, até 200); associa pelo nº de estudante no nome do ficheiro |
| GET | `/api/tipos-documento/{tipoId}/em-falta` | Estudantes ativos sem documento deste tipo (paginado) |
| GET | `/api/documentos/contestados` | Documentos `CONTESTADO`, com a mensagem do estudante (paginado, mais antigos primeiro) |
| GET | `/api/documentos/{id}/ocorrencias` | Histórico do documento (2.1) |

**Carregamento em lote**

- O nome do ficheiro sem `.pdf` (ignorando maiúsculas e espaços) tem de ser igual a um `numeroEstudante` da instituição.
- Resposta (igual em simulação e gravação): `{ "associados": [{ficheiro, estudanteId, nome, numero, substitui}], "semEstudante": [ficheiro], "repetidos": [ficheiro], "invalidos": [{ficheiro, motivo}] }`.
- `simular=true` não grava nada. `simular=false` grava só os `associados`, numa transação por ficheiro (um ficheiro inválido não impede os outros).
- Só tipos `INSTITUICAO`: outro tipo → **422** `Só se carregam documentos de tipos emitidos pelo INSUTEC.`
- Cada ficheiro segue as regras atuais (PDF, até 5 MB).

**Fila de validação** (`GET /api/documentos/pendentes`): passa a ter só tipos `ESTUDANTE` com `exige_validacao = true` (na prática, a carta de recomendação).

### Estudante

| Verbo | Rota | Para quê |
|---|---|---|
| POST | `/api/estudantes/me/documentos/{tipoId}/confirmar` | Confirmar e submeter um documento institucional |
| POST | `/api/estudantes/me/documentos/{tipoId}/relatar` | `{ "mensagem": "…" }` — relatar uma inconsistência |

`GET /api/estudantes/me/documentos` passa a devolver, por tipo, `origem` e `exigeValidacao`, e no documento a `mensagemEstudante` (se contestado).

### Empresa

Os documentos visíveis para a empresa passam a indicar a origem (`"origem": "INSTITUICAO"`), para o frontend mostrar "Emitido pelo INSUTEC".

## 5. Calendário do ano letivo

Tabelas novas `ano_letivo` (instituição, designação `2026/2027`, início, fim, ativo) e `etapa_ano_letivo` (ano letivo, tipo, início, fim).

| Tipo de etapa | Nome mostrado |
|---|---|
| `REGISTO_DOCUMENTACAO` | Registo e documentação |
| `CANDIDATURAS` | Candidaturas |
| `PREPARACAO` | Preparação dos estágios |
| `ESTAGIOS` | Estágios |
| `RELATORIOS_AVALIACAO` | Relatórios e avaliação |

- Cada ano letivo tem as cinco etapas, uma de cada tipo. As etapas podem sobrepor-se (o registo continua durante as candidaturas), mas têm de estar dentro do ano letivo e ter início ≤ fim.
- Só um ano letivo ativo por instituição.
- **Etapa atual** = a etapa cujo intervalo contém hoje (data de Luanda); havendo duas, a que começou mais tarde (no exemplo, em outubro é "Candidaturas").

| Verbo | Rota | Acesso |
|---|---|---|
| GET | `/api/anos-letivos` · `/api/anos-letivos/atual` | INSTITUICAO, ADMIN |
| POST | `/api/anos-letivos` (com as cinco etapas) | INSTITUICAO, ADMIN |
| PUT | `/api/anos-letivos/{id}` | INSTITUICAO, ADMIN |
| PATCH | `/api/anos-letivos/{id}/ativar` | INSTITUICAO, ADMIN |

Erros: **422** `As datas da etapa "Candidaturas" têm de estar dentro do ano letivo.` · `A etapa "…" começa depois de terminar.` · `Falta a etapa "…".` · **409** `Já existe o ano letivo 2026/2027.`

## 6. Resumo do painel da coordenação

`GET /api/painel/coordenacao` (INSTITUICAO, ADMIN):

```json
{
  "anoLetivo": { "id": 1, "designacao": "2026/2027", "inicio": "2026-09-15", "fim": "2027-07-31",
    "etapas": [ { "tipo": "CANDIDATURAS", "nome": "Candidaturas", "inicio": "2026-10-01", "fim": "2026-11-30" } ],
    "etapaAtual": "CANDIDATURAS", "diasAteFimEtapa": 31 },
  "totais": { "cursosAtivos": 4, "empresas": 12, "empresasAprovadas": 9 },
  "candidaturas": { "porAnalisar": 29, "emEntrevista": 8, "comOferta": 26, "confirmadas": 21 },
  "pendentes": { "inconsistencias": 2, "declaracoesPorCarregar": 73, "cartasPorValidar": 2, "estagiosSemOrientador": 3 },
  "porCurso": [ { "cursoId": 1, "nome": "Engenharia Informática", "estudantes": 92, "aptos": 70, "candidaturas": 48, "estagios": 12 } ]
}
```

- `anoLetivo` é `null` se não houver ano letivo ativo (o frontend pede para o configurar).
- `candidaturas`: candidaturas submetidas dentro do ano letivo ativo, por estado (`SUBMETIDA`, `EM_ENTREVISTA`, `APROVADA`, `CONFIRMADA`). Sem ano letivo: todas.
- `declaracoesPorCarregar`: soma, por tipo `INSTITUICAO` obrigatório e ativo, dos estudantes ativos sem documento desse tipo.
- `cartasPorValidar`: documentos `PENDENTE` (tipos que exigem validação).
- `estagiosSemOrientador`: estágios `EM_PREPARACAO` ou `EM_CURSO` sem orientador.
- `porCurso`: cursos ativos; `estudantes` = ativos do curso; `aptos` = com `podeCandidatar`; `candidaturas` = como acima, do curso; `estagios` = estágios não interrompidos do ano letivo.
- Calculado com consultas agregadas (não um pedido por estudante). Alvo: < 300 ms com 2000 estudantes.

## 7. Testes e documentação

- Testes unitários dos estados novos (confirmar, relatar, substituir, bloqueios do estudante), do carregamento em lote (associação pelo nome, repetidos, sem estudante, simulação não grava), da situação documental com `POR_CONFIRMAR`, da etapa atual com etapas sobrepostas e do resumo do painel.
- Script e2e `scripts/e2e-fase3a.sh`: coordenação cria tipos com origem, ano letivo, carrega em lote; estudante confirma uma e contesta outra; coordenação substitui; estudante candidata-se.
- Atualizar `docs/api/documentos.md`, nova `docs/api/anos-letivos.md` e `docs/api/painel.md`, `02`, `03` (V17, tabelas novas), `04` (fluxo do documento institucional) e `07`.
