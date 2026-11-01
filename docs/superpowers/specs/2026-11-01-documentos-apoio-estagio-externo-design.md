# Documentos de apoio e estágio externo

**Data:** 2026-11-01 · **Estado:** aprovado pelo utilizador (2026-11-01) · **Migração:** V13

## Objetivo

1. **Documentos de apoio:** a coordenação publica documentos úteis (regulamento da cadeira de estágios, modelo do relatório, ficha oficial de avaliação, …) e escolhe a quem se destinam.
2. **Estágio externo:** um estudante que conseguiu estágio numa empresa que **não está no sistema** (por exemplo, por indicação de um familiar) regista-o sem passar pelas candidaturas: envia o comprovativo da empresa, espera a aprovação da coordenação, recebe um orientador e segue o acompanhamento e a avaliação.

## Fora do âmbito

- Conta no sistema para a empresa externa ou para o seu responsável (não há supervisor).
- Estágio interno (no INSUTEC), que fica para uma fase seguinte.
- Notificações por email (Fase 6).

---

## Parte 1 — Documentos de apoio

### Modelo

Tabela `documento_apoio`:

| Campo | Notas |
|---|---|
| `instituicao_id` | Da coordenação que o publica |
| `titulo` (1–150), `descricao` (até 500) | |
| `ficheiro_id` | PDF ou Word (`.docx`), até **10 MB** |
| `para_estudantes`, `para_orientadores`, `para_supervisores` | Pelo menos um verdadeiro |
| `ativo` | Retirar sem apagar |
| `publicado_por_id`, `criado_em`, `atualizado_em` | |

O ficheiro é validado pelo conteúdo, como os PDFs atuais: PDF começa por `%PDF-`; `.docx` é um ZIP (`PK\x03\x04`) com o tipo `application/vnd.openxmlformats-officedocument.wordprocessingml.document`. O `.doc` antigo não é aceite.

### Rotas

| Verbo | Rota | Acesso | Para quê |
|---|---|---|---|
| GET | `/api/documentos-apoio` | INSTITUICAO, ADMIN | Todos (ativos e retirados) |
| POST | `/api/documentos-apoio` | INSTITUICAO, ADMIN | Publicar (multipart: `ficheiro` + `dados` JSON) |
| PUT | `/api/documentos-apoio/{id}` | INSTITUICAO, ADMIN | Editar título, descrição e destinatários |
| POST | `/api/documentos-apoio/{id}/ficheiro` | INSTITUICAO, ADMIN | Substituir o ficheiro |
| PATCH | `/api/documentos-apoio/{id}/retirar` · `/repor` | INSTITUICAO, ADMIN | Deixar de mostrar / voltar a mostrar |
| GET | `/api/documentos-apoio/para-mim` | ESTUDANTE, ORIENTADOR, SUPERVISOR | Os ativos destinados ao papel de quem pede, da sua instituição |
| GET | `/api/documentos-apoio/{id}/ficheiro` | Coordenação, ou destinatário | Ver ou descarregar |

Regras:
- Sem nenhum destinatário: **400** `Escolha pelo menos um destinatário.`
- Um destinatário que peça um documento retirado ou que não lhe é destinado: **404**.
- O supervisor vê os documentos da instituição do estudante que acompanha. Como há uma só instituição, usa-se a do documento: o supervisor vê os destinados a supervisores.

---

## Parte 2 — Estágio externo

### Percurso

```
Estudante: pedido (empresa + NIF + comprovativo + horário da empresa)
    → Coordenação: aprova (escolhe o orientador) ou rejeita (motivo)
        → Estágio EXTERNO criado, EM_PREPARACAO
            → Orientador: confirma o horário e marca o seu horário de acompanhamento
                → EM_CURSO na data de início (mesmas regras de hoje, sem supervisor)
                    → presença e diário validados pelo orientador
                        → relatório + ficha oficial da empresa em PDF; o orientador transcreve as notas 1–5
```

### Pedido (`pedido_estagio_externo`)

| Campo | Obrigatório | Notas |
|---|---|---|
| `empresa_nome` | Sim | |
| `empresa_nif` | Sim | Sem espaços; até 30 caracteres |
| `empresa_contacto` | Sim | Email ou telefone |
| `empresa_localidade`, `empresa_setor`, `empresa_tipo` (PUBLICA/PRIVADA) | Não | Vão para a ficha oficial |
| `responsavel_nome`, `responsavel_cargo` | Não | Quem acompanha o estudante na empresa (só informativo) |
| `data_inicio`, `data_fim` | Sim | Fim depois do início |
| `modalidade`, `dias_trabalho`, `hora_entrada`, `hora_saida`, `pausa_minutos`, morada/coordenadas | Sim (a morada e as coordenadas só para presencial e híbrido) | O horário **definido pela empresa**, informado pelo estudante. Mesmas regras de hoje (mínimo 80 h previstas) |
| `comprovativo_ficheiro_id` | Sim | Declaração da empresa em PDF (até 5 MB) |
| `estado` | | `PENDENTE` · `APROVADO` · `REJEITADO` · `CANCELADO` |
| `motivo_rejeicao`, `decidido_por_id`, `decidido_em` | | |

Regras:
- Um estudante só tem um pedido `PENDENTE` de cada vez. Não pode pedir se já tiver um estágio que não esteja interrompido: **422** `Já tem um estágio.`
- **Não passa pelas candidaturas:** com um pedido `PENDENTE` ou `APROVADO`, o estudante não se pode candidatar a vagas: **422** `Tem um estágio externo em curso ou por aprovar.` Na **aprovação**, as candidaturas ativas que ainda tenha são retiradas, com o histórico `Retirada: o estudante tem um estágio externo.` (Se o pedido for rejeitado, as candidaturas continuam.)
- **Também não vê as vagas:** com um pedido `PENDENTE` ou `APROVADO`, as rotas de vagas e recomendações do estudante (`GET /api/vagas…` com o papel ESTUDANTE) respondem **422** com a mesma mensagem, e `GET /api/me` traz `estagioExterno: { "estado": "PENDENTE" | "APROVADO" }` para o frontend esconder "Vagas" e "Candidaturas" do menu.
- O estudante pode **cancelar** o pedido enquanto estiver `PENDENTE` (e volta a ver as vagas).
- Rejeitado: o estudante vê o motivo e pode fazer um pedido novo.
- **NIF de empresa registada:** o pedido segue, mas a coordenação vê o aviso `Esta empresa já está registada no sistema (Nome).`
- Os documentos obrigatórios continuam a contar: o estágio só começa com eles validados, como hoje.

### Aprovação (coordenação)

- `POST /api/estagios-externos/pedidos/{id}/aprovar` com `{ "orientadorId": 12 }`:
  - cria (ou reutiliza, pelo NIF) uma `empresa` com `estado_aprovacao = 'EXTERNA'`, sem conta, com o nome, NIF, contacto, localidade, setor e tipo do pedido;
  - cria o `estagio` com `externo = true`, sem candidatura nem vaga, com o orientador, as datas e o horário do pedido;
  - cria a `avaliacao`, como nos outros estágios.
- `POST …/{id}/rejeitar` com `{ "motivo": "…" }` (10–500).
- Na fila (`GET /api/estagios-externos/pedidos?estado=PENDENTE`), cada pedido traz o aviso do NIF, se houver.

### No estágio externo, o orientador faz o papel da empresa

| Ação | Estágio normal | Estágio externo |
|---|---|---|
| Horário, dias, local | Empresa | O estudante informa no pedido; **o orientador confirma** antes do início (pode corrigir um erro de escrita) |
| Horário de acompanhamento | — | **O orientador marca os seus horários** de acompanhamento (dias e horas). Não podem coincidir com o horário de trabalho na empresa: **422** `O acompanhamento não pode coincidir com o horário na empresa.` |
| Validar o diário, devolver, marcar falta | Supervisor | Orientador |
| Tarefas | Supervisor | Orientador |
| Ficha oficial (8 critérios 1–5) | Supervisor preenche | O estudante envia a ficha **assinada e carimbada pela empresa (PDF)**; o orientador transcreve as notas. As sugestões automáticas de assiduidade e pontualidade continuam a aparecer |
| Relatório final, classificação a)–h), fecho | Igual | Igual |

Arranque (`Pendencias`): no externo não se exige supervisor; exige-se **"horário confirmado pelo orientador"**.

### Modelo de dados (V13)

- `estagio`: `candidatura_id` e `vaga_id` passam a aceitar `NULL`; novas colunas `externo BOOLEAN NOT NULL DEFAULT FALSE`, `horario_confirmado_em`, `acompanhamento` (texto curto com os dias e horas do orientador, por exemplo `SEG,QUA 16:00-17:00`). Restrição: `externo` ou `candidatura_id` preenchido.
- `empresa.estado_aprovacao` aceita `EXTERNA`. As empresas externas não aparecem na lista de empresas parceiras nem contam como "empresas aprovadas" no painel.
- `ficha_empresa`: `ficheiro_id` (PDF assinado, no externo).
- Tabelas novas: `documento_apoio` e `pedido_estagio_externo`.

### Rotas do estágio externo

| Verbo | Rota | Acesso |
|---|---|---|
| POST | `/api/estagios-externos/pedidos` (multipart: `comprovativo` + `dados`) | ESTUDANTE |
| GET | `/api/estagios-externos/pedidos/meus` | ESTUDANTE |
| PATCH | `/api/estagios-externos/pedidos/{id}/cancelar` | ESTUDANTE |
| GET | `/api/estagios-externos/pedidos` (`?estado=`) · `/{id}` · `/{id}/comprovativo` | INSTITUICAO, ADMIN |
| POST | `/api/estagios-externos/pedidos/{id}/aprovar` · `/rejeitar` | INSTITUICAO, ADMIN |
| PATCH | `/api/estagios/{id}/confirmar-horario` (com correções opcionais) · `/acompanhamento` | ORIENTADOR do estágio |
| POST | `/api/avaliacoes/{id}/ficha/ficheiro` | ESTUDANTE do estágio externo |

As rotas atuais do diário, das tarefas e da ficha passam a aceitar o orientador quando o estágio é externo.

---

## Frontend (entregas seguintes)

- **Coordenação:** página "Documentos de apoio" (publicar, editar destinatários, substituir, retirar); fila "Estágios externos" (comprovativo, aviso do NIF, aprovar com orientador, rejeitar).
- **Estudante:** "Documentos de apoio" (ver/descarregar); com estágio externo, sem "Vagas" nem "Candidaturas" no menu; "Estágio externo" (pedido com o comprovativo e o horário; estado do pedido); no estágio, enviar a ficha assinada.
- **Orientador e supervisor:** os documentos de apoio entram quando as suas áreas existirem no frontend.

## Testes

- Unitários: destinatários e acessos dos documentos de apoio (incluindo retirado → 404 e `.docx` falso); pedido (um pendente, candidaturas retiradas, bloqueio das candidaturas, aviso do NIF, cancelar, rejeitar e pedir de novo); aprovação (empresa EXTERNA reutilizada pelo NIF, estágio sem candidatura, avaliação criada); orientador valida o diário só no externo; acompanhamento que coincide com o horário → 422; arranque sem supervisor; ficha transcrita com o PDF.
- e2e `scripts/e2e-externo.sh`: publicar documentos para estudantes e orientadores → cada um vê os seus; pedido → aprovação → horário confirmado → presença validada pelo orientador → ficha em PDF transcrita → relatório → classificação.
