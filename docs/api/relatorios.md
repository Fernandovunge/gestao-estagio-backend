# Relatórios — `/api/relatorios` (relatórios, passo 1)

[← Guia da API](README.md)

Relatórios formais para **descarregar em PDF ou Excel**. O PDF é gerado no servidor a partir de XHTML (OpenHTMLtoPDF, letras Public Sans e Source Serif 4 embutidas), com cabeçalho institucional, referência, numeração de páginas e cabeçalhos de tabela na cor do papel (empresa `#173f46`, coordenação `#1d4ed8`). O Excel (FastExcel) tem uma folha por secção, com números e percentagens como valores. Desenho em `docs/superpowers/specs/2026-12-04-relatorios-design.md` (frontend).

Existem o **relatório da empresa** (passo 1) e o seu **envio semanal por email** (passo 2). Os relatórios da coordenação (passo 3) vêm depois.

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

### Como testar

`bash scripts/e2e-relatorios.sh` (15 passos, base temporária, email desligado: o envio em si está coberto pelos testes de integração).
