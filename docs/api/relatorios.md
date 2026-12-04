# Relatórios — `/api/relatorios` (relatórios, passos 1 a 3b)

[← Guia da API](README.md)

Relatórios formais para **descarregar em PDF ou Excel**. O PDF é gerado no servidor a partir de XHTML (OpenHTMLtoPDF, letras Public Sans e Source Serif 4 embutidas), com cabeçalho institucional, referência, numeração de páginas e cabeçalhos de tabela na cor do papel (empresa `#173f46`, coordenação `#1d4ed8`). O Excel (FastExcel) tem uma folha por secção, com números e percentagens como valores. Desenho em `docs/superpowers/specs/2026-12-04-relatorios-design.md` (frontend).

Existem o **relatório da empresa** (passo 1), o seu **envio semanal por email** (passo 2) e os primeiros **relatórios da coordenação** (passo 3a: pauta, mapa e estudantes sem estágio). Os outros relatórios da coordenação (passo 3b) vêm depois.

## `GET /api/relatorios/empresa?de={data}&ate={data}&formato=pdf|xlsx`

**Acesso:** EMPRESA (só a própria empresa). Outros papéis → 403; sem token → 401.

| Parâmetro | Obrigatório | Regras |
|---|---|---|
| `de` | sim | Data `AAAA-MM-DD`, primeiro dia do período (dias de Luanda) |
| `ate` | sim | Data `AAAA-MM-DD`, último dia do período, incluído |
| `formato` | não | `pdf` (por omissão) ou `xlsx`, em minúsculas |

**Resposta `200 OK`:** o ficheiro, com `Content-Type` `application/pdf` ou `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` e `Content-Disposition: attachment; filename*=UTF-8''Relatorio_<Empresa>_<de>_<ate>.pdf` (ex.: `Relatorio_Kianda_Tech_Lda_2026-11-23_2026-11-29.pdf`).

| Código | Mensagem | Quando |
|---|---|---|
| 422 | `A data de início tem de ser anterior ou igual à data de fim.` | `de` depois de `ate` |
| 422 | `O período não pode passar de um ano.` | Mais de 366 dias |
| 422 | `O período não pode terminar depois de hoje.` | `ate` depois de hoje (Luanda) |
| 400 | — | Data mal escrita, parâmetro em falta ou `formato` desconhecido |

Cada descarga fica no registo de acessos como `RELATORIO_EMITIDO`, com o identificador `empresa:<de>:<ate>:<formato>` (ver [seguranca.md](seguranca.md)).

### Conteúdo

Cabeçalho com a entidade acolhedora (nome e NIF), o período, o destinatário ("Responsável pelos estágios"), a data de emissão e a referência `RS-<n.º da empresa>-<ano>-<semana ISO>` (ex.: `RS-0527-2026-48`).

1. **Síntese** — um parágrafo em português formal, com os números por extenso.
2. **Assuntos pendentes de decisão** (prioridade *Alta* ou *Média*): candidaturas sem resposta (Alta com mais de 5 dias), ofertas sem resposta do candidato (Alta a 2 dias ou menos do prazo), estágios em preparação com pendências que começam em 7 dias ou menos (Alta a 2 dias ou menos, ou "Início ultrapassado há N dias"), registos de diário por validar por supervisor (Alta com mais de 3 dias), fichas de avaliação por preencher.
3. **Acompanhamento dos estágios em curso** — estagiário, supervisor, assiduidade, atividades no prazo, diário por validar e observação ("Assiduidade abaixo de 85 %", atividades em atraso, "Iniciado a …").
4. **Movimento de estágios e recrutamento** — candidaturas recebidas, estágios iniciados, concluídos e interrompidos, vagas publicadas / encerradas (`vaga.encerrada_em`, V29): no período, no período anterior com a mesma duração e acumulado no ano letivo ativo mais recente. As colunas chamam-se "Semana 48"/"Semana 47" para uma semana de segunda a domingo, "Novembro"/"Outubro" para um mês inteiro e "Período"/"Período anterior" nos restantes casos.
5. **Situação das vagas abertas** — por vaga: candidaturas, entrevistas, ofertas, aceitações e lugares por preencher.

Secções sem linhas não aparecem no PDF (a numeração ajusta-se); o Excel tem sempre as quatro folhas (Pendentes, Estágios, Movimento, Vagas).

## Envio semanal por email (passo 2)

Todas as **segundas-feiras a partir das 07:00 (Luanda)** o relatório da semana anterior (segunda a domingo) vai por email ao responsável de cada empresa, com o PDF **resumido** em anexo.

**Quem recebe:** empresas `APROVADA`, com a conta ativa, o envio ligado e o responsável com a conta ativa, que nessa semana tenham pelo menos um processo a decorrer:
- um estágio (não externo) em preparação ou em curso;
- um estágio concluído ou interrompido nessa semana;
- uma vaga `PUBLICADA`;
- uma candidatura `SUBMETIDA` (por responder).

**O email:** assunto `Relatório semanal de estágios — <empresa> — <23 a 29 nov. 2026>`; carta formal ("Exmo.(a) Senhor(a) Responsável,"), assuntos pendentes numerados como no PDF (ou "Não há assuntos pendentes de decisão."), botão "Aceder ao sistema" e a assinatura "Sistema de Gestão de Estágios do INSUTEC". Anexo `Relatorio_Semanal_<Empresa>_<ano>-S<semana>.pdf` (ex.: `Relatorio_Semanal_Kianda_Tech_Lda_2026-S48.pdf`). No sino fica o aviso `RELATORIO_SEMANAL` "Relatório semanal enviado", com ligação a `/empresa/relatorios`.

**Fiabilidade:**
- O envio é um aviso da fila de emails (`notificacao`): 3 tentativas (logo, após 1 e 5 min) e, à terceira falha, uma falha `EMAIL` para o ADMIN. O PDF é gerado **no momento do envio**, não fica guardado.
- O trabalho corre de hora a hora à segunda, das 07:00 às 23:00 (`app.relatorios.semanal-cron`, por omissão `0 0 7-23 * * MON`, Luanda): um servidor em baixo às 07:00 envia quando volta. O índice único `uk_notificacao_relatorio_semanal` (V30) garante **um só envio por empresa e semana** (referência `relatorio-semanal:<empresa>:<segunda-feira>`).
- Com `MAIL_HOST` vazio não é criado nada.
- Uma empresa que falhe não trava as outras: fica uma falha `RELATORIO_SEMANAL` (chave `empresa:<id>`) nas falhas do ADMIN.

### `GET /api/relatorios/empresa/envio-semanal`

**Acesso:** EMPRESA. **Resposta `200`:** `{"ligado": true, "email": "rh@kianda.ao"}` — `email` é o do responsável. Ligado por omissão.

### `PUT /api/relatorios/empresa/envio-semanal`

**Acesso:** EMPRESA. **Corpo:** `{"ligado": false}` (obrigatório; em falta → `400`). **Resposta `200`:** a mesma forma do GET. Um aviso já posto na fila nessa semana segue na mesma.

## Relatórios da coordenação (passos 3a e 3b)

### `GET /api/relatorios/coordenacao/{tipo}?anoLetivoId={id}&cursoId={id}&formato=pdf|xlsx`

**Acesso:** INSTITUICAO, só sobre a própria instituição. Outros papéis (incluindo ADMIN) → 403; sem token → 401.

| Parâmetro | Obrigatório | Regras |
|---|---|---|
| `tipo` | sim | `pauta` (Pauta Consolidada por Curso), `mapa` (Mapa Geral de Estágios), `sem-estagio` (Estudantes sem Estágio), `taxa` (Taxa de Aprovação e Aproveitamento), `horas` (Assiduidade e Cumprimento de Horas), `entidades` (Entidades Acolhedoras) ou `documentacao` (Controlo de Documentação) |
| `anoLetivoId` | não | Por omissão o ano letivo ativo |
| `cursoId` | não | Por omissão todos os cursos |
| `formato` | não | `pdf` (por omissão) ou `xlsx` |

**Resposta `200 OK`:** o ficheiro, com `Content-Disposition` `<Título>_<ano>[_<Curso>].<ext>`, sem acentos (ex.: `Pauta_Consolidada_por_Curso_2026-2027_Engenharia_Informatica.pdf`).

| Código | Mensagem | Quando |
|---|---|---|
| 400 | `Relatório desconhecido.` | `tipo` fora destes sete |
| 404 | `Ano letivo não encontrado.` | Ano inexistente ou de outra instituição |
| 404 | `Curso não encontrado.` | Curso inexistente ou de outra instituição |
| 422 | `Não há ano letivo ativo. Escolha um ano letivo.` | Sem `anoLetivoId` e sem ano ativo |

Cada descarga fica no registo de acessos como `RELATORIO_EMITIDO`, com o identificador `coordenacao:<tipo>:<anoLetivoId>:<cursoId|todos>:<formato>`.

O documento usa a cor da coordenação (`#1d4ed8`, também nos cabeçalhos do Excel), a referência `RC-<P|M|A|T|H|N|D>-<ano>-<mês>` da emissão e a identificação Âmbito (ano letivo e curso ou "Todos os cursos"), Período, Pedido por e Emitido em.

### Regras de dados

- **Estágios do ano:** os confirmados entre o primeiro e o último dia do ano letivo (dias de Luanda), de estudantes da instituição — o mesmo critério das [estatísticas](estatisticas.md).
- **Pauta:** estágios do ano `CONCLUIDO` ou `INTERROMPIDO`, um bloco por curso (por nome; "Sem curso" no fim). Colunas: N.º, Estudante, Entidade, Ficha da empresa (0–20 = resultado da ficha submetida × 4), Relatório (média pesada de a)–g) com os pesos da avaliação), Horas validadas, Classificação final (só com a avaliação fechada) e Resultado: Aprovado, Reprovado (a vermelho), Desistente (interrompido), Por avaliar (sem avaliação fechada) ou Em revisão (reaberta). Por curso: "Avaliados · Aprovados · Reprovados · Média". Excel: uma folha por curso.
- **Mapa** (A4 deitado): os estudantes com um estágio do ano (confirmado no ano ou, confirmado antes, ainda em preparação ou em curso), mais os de conta ativa que ainda não foram aprovados em nenhum estágio. O estado vem do mais recente desses estágios: Em preparação, Em curso, Concluído, Reprovado (concluído com avaliação fechada e reprovada) ou Desistente; sem estágio no ano, A aguardar aprovação (pedido externo pendente) ou Em busca. Colunas: N.º, Estudante, Curso, Estado, Entidade, Orientador, Início, Fim; totais pelos sete estados. Excel: folhas Estudantes e Totais.
- **Sem estágio:** só a partir do início da etapa de Preparação (sem essa etapa, do início do ano letivo); antes disso o documento diz quando começa. Os estudantes do mapa em Em busca ou A aguardar aprovação, com o motivo (o primeiro que se aplica): Pedido de estágio externo por aprovar, Documentos rejeitados, Documentos por validar, Sem candidaturas, Candidaturas sem oferta aceite; as candidaturas submetidas no ano e a última atividade (candidatura, documento ou pedido externo). Excel: folhas Estudantes e Por motivo.

- **Taxa** (T): por curso, com as contas da pauta: Avaliados (avaliação fechada), Aprovados, Reprovados, Desistentes (interrompidos), Taxa de aprovação (aprovados ÷ avaliados, % inteiros) e Média final (uma casa), mais a linha Total. Depois a evolução da taxa e da média por curso no ano escolhido e em até três anos letivos anteriores da instituição (pela data de início), "—" onde não houve avaliados. A síntese compara com o ano anterior. Excel: folhas Por curso, Evolução da taxa e Evolução da média.
- **Horas** (H, A4 deitado): os estágios do ano em curso, concluídos ou interrompidos (não os em preparação). Horas exigidas: 80 (o mínimo do regulamento); no estágio interno, as do plano do curso quando forem mais. Horas cumpridas: as validadas na avaliação fechada; antes disso, no externo registado já terminado, as declaradas, e nos outros as validadas no diário. Cumprimento (cumpridas ÷ exigidas) a vermelho abaixo de 100 % num estágio concluído; assiduidade (a do acompanhamento, "—" sem diário) a vermelho abaixo de 85 %. Excel: folha Por estudante.
- **Entidades** (N): as entidades com vagas publicadas no ano letivo (sem cursos-alvo ou com um curso-alvo da instituição; com `cursoId`, desse curso) ou com estágios do ano de estudantes da instituição (do curso, com `cursoId`). Colunas: Entidade, Setor, Vagas publicadas, Lugares oferecidos, Estágios do ano, Em curso, Concluídos, e a linha Total; as entidades externas e a interna têm "—" nas vagas. Ordem: mais estágios primeiro, depois o nome. Excel: folha Por entidade.
- **Documentação** (D, A4 deitado): os estudantes do mapa. Uma coluna por tipo de documento ativo da instituição (Validado, Por validar, Rejeitado, Em falta; "—" num tipo não obrigatório que não foi enviado), Plano de atividades (Formalizado, Por formalizar; "—" sem estágio ou no externo sem acompanhamento) e Relatório final (Entregue, Devolvido, Em falta, só no estágio concluído; "—" nos outros). Rejeitado e Em falta a vermelho. Depois as contagens por tipo de documento. Excel: folhas Estudantes e Por documento.

### `GET /api/relatorios/coordenacao/declaracao-orientacao/{orientadorId}?anoLetivoId={id}`

**Acesso:** INSTITUICAO, como acima. Só PDF.

A Declaração de Orientação (referência `RC-C-<ano>-<mês>`): "Declara-se, para os devidos efeitos, que <Nome> orientou, no ano letivo <ano>, os seguintes estágios curriculares:", com a tabela Estudante, Curso, Entidade, Período e Classificação; depois "Luanda, <dia> de <mês> de <ano>." e o espaço para a assinatura da Coordenação de Estágios. Só entram os estágios do ano desse orientador `CONCLUIDO` com a avaliação `FECHADA`.

**Resposta `200 OK`:** o PDF, `Declaracao_de_Orientacao_<Nome>_<ano>.pdf`.

| Código | Mensagem | Quando |
|---|---|---|
| 404 | `Orientador não encontrado.` | Não é orientador ou é de outra instituição |
| 404 | `Ano letivo não encontrado.` | Ano inexistente ou de outra instituição |
| 422 | `Este orientador não tem estágios concluídos e avaliados no ano letivo.` | Nenhum estágio nessas condições |
| 422 | `Não há ano letivo ativo. Escolha um ano letivo.` | Sem `anoLetivoId` e sem ano ativo |

Fica no registo de acessos como `RELATORIO_EMITIDO`, `coordenacao:declaracao:<orientadorId>:<anoLetivoId>:pdf`.

### Como testar

`bash scripts/e2e-relatorios.sh` (41 passos, base temporária, email desligado: o envio semanal em si está coberto pelos testes de integração).
