# Relatórios — `/api/relatorios` (relatórios, passo 1)

[← Guia da API](README.md)

Relatórios formais para **descarregar em PDF ou Excel**. O PDF é gerado no servidor a partir de XHTML (OpenHTMLtoPDF, letras Public Sans e Source Serif 4 embutidas), com cabeçalho institucional, referência, numeração de páginas e cabeçalhos de tabela na cor do papel (empresa `#173f46`, coordenação `#1d4ed8`). O Excel (FastExcel) tem uma folha por secção, com números e percentagens como valores. Desenho em `docs/superpowers/specs/2026-12-04-relatorios-design.md` (frontend).

Neste passo existe só o **relatório da empresa**. O envio semanal por email (passo 2) e os relatórios da coordenação (passo 3) vêm depois.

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

### Como testar

`bash scripts/e2e-relatorios.sh` (10 passos, base temporária, email desligado).
