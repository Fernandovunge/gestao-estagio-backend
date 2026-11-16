# 7. Estado, limitações e próximas fases

## 7.1 Estado atual (2026-11-04)

| Fase | Estado | Entregue |
|---|---|---|
| 0 — Estabilizar | ✅ | Fluxo de empresas/vagas corrigido; configuração por `.env`; Flyway protegido contra apagar a base |
| 1 — Contas e perfis | ✅ | Migrations V9 e V10; orientadores, supervisores, cursos, perfil do estudante, competências, CV, documentos com validação, `/api/me`, gestão central de contas; 111 testes unitários; e2e `scripts/e2e-fase1.sh` |
| 2 — Candidaturas | ✅ | Migration V12; candidatura com triagem, entrevista, oferta com prazo, confirmação; retiradas, vaga preenchida e expiração automáticas; histórico; documentos visíveis para a empresa; 210 testes unitários; e2e `scripts/e2e-fase2.sh` |
| 3 — Compatibilidade (IA) | ✅ | Serviço Python `gestao-estagios-ia` (vetores com sentence-transformers, texto do CV com pypdf); migration V13 (pgvector `vetor_ia`, competências e cursos-alvo da vaga, `aceitaDeslocar`); vetores em segundo plano; compatibilidade em 4 componentes explicada; recomendações; ordenação dos candidatos; 325 testes unitários + 24 em Python; e2e `scripts/e2e-fase3.sh` |
| Segurança do login | ✅ | Migration V14; bloqueio de 15 min após 5 falhas (por identificador, também inexistente); limite de 20 pedidos/min por IP (429); senha de 12+ para ADMIN e coordenação; registo de acessos para o ADMIN (`/api/seguranca/acessos`, 180 dias); e2e `scripts/e2e-seguranca.sh` |
| 4 — Estágio | ✅ | Migrations V15 e V16; estágio criado na confirmação; preparação (empresa) e orientador (coordenação); início e conclusão automáticos; registo diário com prazos, devolução e validação em lote; dias especiais; tarefas com conclusão por silêncio; observações do orientador; interrupção e pedidos; resumo com indicadores; 482 testes unitários; e2e `scripts/e2e-fase4.sh` |
| Coordenação (frontend Fase 3 A) | ✅ | Migrations V17 e V18; tipo de documento com `origem` (rótulo "Emitido pelo INSUTEC") e `exigeValidacao` (sem validação = `DISPENSADA`, fica logo entregue); declarações do INSUTEC enviadas pelo estudante; calendário do ano letivo (cinco etapas, etapa atual); resumo do painel da coordenação; cursos inativos (`?todos=true`); e2e `scripts/e2e-fase3a.sh` |
| 5A — Presença | ✅ | Migration V19; horário, modalidade e local definidos pela empresa (mínimo 80 h previstas); "Cheguei"/"Saí" com a hora do servidor e a localização; avisos (atraso, saída antecipada, fora do local, sem localização, saída manual, sem marcação); "Marcar falta"; pontualidade de chegada no resumo; 542 testes unitários; e2e `scripts/e2e-fase5a.sh` |
| Documentos de apoio e estágio externo | ✅ (2026-11-01) | Migration V13; documentos de apoio da coordenação (PDF/Word até 10 MB, destinatários por documento); estágio em empresa fora do sistema (pedido com comprovativo e NIF, aprovação da coordenação com orientador, empresa EXTERNA, sem vagas nem candidaturas; o orientador confirma o horário, marca o acompanhamento, valida o diário e transcreve a ficha assinada em PDF); 701 testes unitários; e2e `scripts/e2e-externo.sh` |
| 5B — Avaliação | ✅ | Migration V20; avaliação segundo o regulamento do INSUTEC: ficha oficial da empresa (8 critérios 1–5, sugestões de assiduidade e pontualidade com prova), relatório final em PDF (intercalar opcional), critérios a)–g) pelo orientador + h) = ficha × 4, fecho por regras (80 h, prazos, sem ficha, sem relatório), reabertura pela coordenação; 606 testes unitários; e2e `scripts/e2e-fase5b.sh` |
| Acompanhamento do orientador | ✅ (2026-11-03) | Sem migração; `GET /api/estagios/acompanhamento` (só ORIENTADOR; `?todos=true` inclui interrompidos e fechados): por estágio, horas validadas, previstas e esperadas até hoje, assiduidade, registos por validar (externo), horário por confirmar, relatório entregue, estado da avaliação e risco (`HORAS` abaixo de 80 % do esperado ou `ASSIDUIDADE` abaixo de 85 %), com uma consulta por tabela; `notaPrevista` na avaliação para orientador, coordenação e ADMIN, com os pesos configurados; 741 testes unitários; passos novos no e2e `scripts/e2e-externo.sh` |
| Supervisor e ações de grupo | ✅ (2026-11-03) | Sem migração; `GET /api/estagios/acompanhamento` também para o SUPERVISOR (os seus estágios; `fichaSubmetida`, `prazoFicha`; por omissão sem as fichas já submetidas); fila `GET /api/registos/por-validar` (supervisor: todos os seus; orientador: só os externos) e `POST /api/registos/validar-lote` entre estágios; `POST /api/tarefas/lote` e `POST /api/dias-especiais/lote` (até 50 estágios, tudo ou nada, o 422 diz em quem); `horarioPorConfirmar` só em preparação; 757 testes unitários; e2e `scripts/e2e-supervisor.sh` |
| Área da empresa (backend) | ✅ (2026-11-06) | Sem migração; `GET /api/estagios/acompanhamento` também para a EMPRESA (os estágios da empresa sem os externos; por omissão em preparação e em curso) e, para todos, `supervisor`, `pendencias` (só em preparação: supervisor, datas, horário, local) e `interrupcaoPedidaEm` (os pedidos abertos numa só consulta); 927 testes unitários; passos novos no `scripts/e2e-supervisor.sh` |
| Vagas e candidaturas da empresa (backend) | ✅ (2026-11-06) | Migração **V17** (`vaga_alteracao`); `PUT /api/vagas/{id}` (rascunho livre; publicada com alterações simples logo e críticas com 409 + `confirmarCriticas` quando há candidaturas ativas; data só adia; lugares ≥ ofertas + confirmações); competências obrigatórias e cursos-alvo também críticos; `GET /api/vagas/minhas/{id}` e `/{id}/alteracoes`; aviso `VAGA_ALTERADA` (★) aos candidatos ativos; funil `candidaturas` e filtro `estado` em `/vagas/minhas`; avisos da empresa ligam a `/empresa/vagas/{id}`; 953 testes unitários; e2e `scripts/e2e-vagas.sh`. **Próxima migração livre: V19** (V18 = `tipo_documento.aplica_a`, 2026-11-12) |
| 6 — Notificações | ✅ backend (2026-11-04) | Migração V15 (`notificacao`); avisos na aplicação para 27 tipos de acontecimento (candidaturas, documentos, empresas, estágio, avaliação, estágio externo), com quem fez a ação de fora; tempo real por SSE (`/api/notificacoes/stream`, 5 ligações por utilizador, ping 25 s); email por SMTP (Gmail com senha de aplicação; desde 2026-11-05 pelo Brevo) só para os importantes, por uma fila na base com 3 tentativas; senhas temporárias e links de convite por email, na resposta só se o email falhar (`credenciaisEnviadas`); lembrete 24 h antes de a oferta expirar; limpeza dos lidos ao fim de 90 dias; 865 testes unitários; e2e `scripts/e2e-fase6.sh` |
| Área do ADMIN (backend) | ✅ (2026-11-04) | Migração V16 (`redefinicao_senha`); `GET /api/painel/admin` (empresas, contas, acessos 24 h e 7 dias em dias de Luanda, email, IA) e `/emails-falhados`; `GET /api/seguranca/bloqueios`; `bloqueadaAte` e `ultimoAcesso` nas contas; `contaPorAtivar` e `conviteExpiraEm` nas empresas; `POST /api/usuarios/admin`; desativação de ADMIN segura com pedidos simultâneos; repor a senha de outro ADMIN por link de redefinição enviado por email (`POST /api/auth/redefinir-senha`); 909 testes unitários; e2e `scripts/e2e-admin.sh` |
| Coordenação: orientadores e estágios | ✅ (2026-11-05) | Sem migração; `GET /api/estagios` com os filtros da coordenação (`semOrientador`, `interrupcaoPedida`, `termo`, `cursoId`, `orientadorId`); `estagiosAtivos` em cada orientador (uma contagem agrupada); fila `GET /api/pedidos-interrupcao?estado=`; `PATCH /api/estagios/orientador-lote` (até 50, tudo ou nada, por ordem crescente); `pendentes.pedidosInterrupcao` no painel; `cursoNome` no estágio; 920 testes unitários; e2e `scripts/e2e-coordenacao-c.sh` |
| 7 A — Estatísticas do ano letivo (backend) | ✅ (2026-11-10) | Sem migração; `GET /api/estatisticas/coordenacao?anoLetivoId=` (procuraram, colocados e taxa por curso, mediana dos dias até ao estágio, funil, empresas, notas, horas, interrupções por origem), calculado sobre as datas do ano letivo em Luanda; e2e `scripts/e2e-estatisticas.sh` |
| Plano de atividades da empresa (backend) | ✅ ramo `plano-atividades` (2026-11-15), junta-se com o frontend | Migração **V19** (`plano_modelo`, `plano_modelo_atividade`, `atividade`, `atividade_submissao`, `atividade_anexo`, `atividade_historico`; apaga as tarefas). **As tarefas do supervisor saíram**: a empresa define o plano (modelos com prazo em "dia N", aplicados na preparação; alteráveis depois do início só nas atividades por submeter, com cancelamento motivado); pendência `Falta o plano de atividades.`; o estagiário entrega até às 23:59 do prazo (Luanda), com descrição e até 3 anexos PDF/PNG/JPEG, e não altera a entrega; o supervisor (orientador no externo) valida ou rejeita (comentário obrigatório) e dá novo prazo; tarefa de hora a hora marca "não entregue" e lembra 2 dias antes; 6 avisos novos (3 com email); `atividades` no resumo e na ficha (prova); risco `ATIVIDADES`; `max-request-size` 31MB; e2e `scripts/e2e-plano.sh`. **Próxima migração livre: V20**. Ver [api/atividades.md](api/atividades.md) |
| Alertas de falhas para o ADMIN (backend) | ✅ ramo `alertas-falhas` (2026-11-16), junta-se com o frontend | Migração **V20** (`falha_sistema`); falhas da IA (vetor em ERRO, lote, serviço em baixo 30 min com resolução automática), das transições dos estágios, dos prazos das atividades e dos emails esgotados; aviso `FALHA_SISTEMA` (sino + email, 1 por tipo por hora); `GET /api/admin/falhas`, `POST /api/admin/falhas/{id}/resolver`; `falhasEmAberto` no painel; e2e em `scripts/e2e-admin.sh`. **Próxima migração livre: V21** (Fase 7 B). Ver [api/falhas.md](api/falhas.md) |
| Plano de atividades ajustado ao documento de estruturação (backend) | ✅ ramo `plano-ajustado` (2026-11-16), junta-se com o frontend | Migração **V21**; Plano Base com enquadramento, objetivos, competências, fases e campos do documento em cada atividade (gravação por etapas com avisos de consistência); `PUT /api/vagas/{id}/plano-base` e `planoBase` na vaga (alteração crítica com candidatos); aplicação automática ao definir as datas; `GET/PUT /api/estagios/{id}/plano`; formalização no início e justificação obrigatória depois; supervisor detalha tarefas e ajusta datas/orientações/responsável; tarefas (`/api/atividades/{id}/tarefas…`, marcar, começar); estados `EM_EXECUCAO` e `EM_CORRECAO`; `pedir-correcoes` e nova versão; aviso `ATIVIDADE_CORRECAO` ★; resumo com `emExecucao`, `emCorrecao`, `progressoTarefas`; e2e `scripts/e2e-plano.sh`. **Próxima migração livre: V22** (Fase 7 B). Ver [api/atividades.md](api/atividades.md) |

> Os números das migrações nesta tabela são os da numeração antiga (V1–V20). Em 2026-11-01 as migrações foram reescritas de raiz, em português e por módulo (V1–V12); ver [3.6](03-arquitetura.md#36-modelo-de-dados).

## 7.2 Limitações conhecidas

Comportamentos atuais que convém conhecer ao testar. Alguns foram adiados de propósito; outros são pequenas
inconsistências a corrigir numa fase próxima.

### Adiados de propósito

| Limitação | Efeito hoje | Quando se resolve |
|---|---|---|
| Âmbito por instituição em algumas rotas de estudantes | `GET /api/estudantes`, `/{id}`, `/{id}/perfil`, `/{id}/cv` e `/{id}/documentos` não filtram pela instituição de quem pede. Com uma só instituição (INSUTEC) não tem efeito prático | Quando houver mais de uma instituição |
| Verificação automática (IA) de documentos | Os campos `verificacao_auto_*` e `permiteValidacaoAutomatica` existem, mas estão sempre vazios / `false`. Precisa de OCR | A decidir |
| Motivo de rejeição | Ao validar um documento rejeitado e reaberto, o motivo anterior é limpo; não há histórico de decisões | A decidir |
| Competências da vaga só do catálogo | A empresa só pode pedir competências que já existam no catálogo (criadas por estudantes). Uma competência nova tem de ser escrita nos `requisitos` (entra só na semelhança semântica) | A decidir |
| Procura de talentos | A empresa só vê a compatibilidade de quem se candidatou; ver estudantes recomendados (com consentimento) ficou adiado | A decidir |
| CV digitalizado | Um CV que é só imagem não tem texto: a compatibilidade usa apenas o resto do perfil | Com OCR |
| Desativar uma empresa ou um estudante | As candidaturas em curso não mudam automaticamente | A decidir |
| Estado `CANCELADA` da vaga | Existe na base, mas não há rota para cancelar | A decidir |
| Tempo real com várias instâncias | As ligações SSE ficam na memória de **uma** instância do backend; com várias, um aviso só chegaria em tempo real a quem estivesse ligado à mesma instância (os outros veem-no ao abrir a aplicação) | Canal partilhado (ex.: `LISTEN/NOTIFY` do PostgreSQL) quando houver mais de uma instância |
| Limite do Brevo | 300 emails por dia no plano gratuito; acima disso o Brevo recusa e os emails ficam `FALHOU` (os avisos continuam no sino) | Plano pago do Brevo, ou outro serviço SMTP (só `.env`) |
| Preferências de notificação | Não se pode desligar o email de um tipo de aviso | A decidir |
| Avisos de presenças validadas e lembretes de prazos do relatório | Não existem (seriam diários) | A decidir |
| Frontend das notificações | O sino, a página de avisos e a mensagem "Enviado para …" (`credenciaisEnviadas: true`) ainda não existem no frontend: com o email ligado, o ecrã de criar conta deixa de mostrar a senha | Plano do frontend |
| Lugar da vaga depois de uma interrupção | Continua ocupado; a vaga não reabre sozinha | A decidir |
| Mudar a data de início depois de começar | Só a data de fim muda durante o estágio | A decidir |
| Segundo fator (TOTP) para ADMIN e coordenação | Só senha. Desenho já pensado: código de uma aplicação (Google/Microsoft Authenticator), obrigatório, ativado por QR no primeiro acesso, 10 códigos de recuperação, outro ADMIN repõe | Melhoria posterior |
| Login do ADMIN só a partir da rede do INSUTEC | O ADMIN pode entrar de qualquer rede | Melhoria posterior (produção) |
| Desbloquear antes dos 15 minutos | Não há botão "desbloquear"; repor a senha tem o mesmo efeito | A decidir |

### Pequenas inconsistências observadas

Da revisão final da segurança do login (efeito pequeno):

| Observação | Efeito hoje |
|---|---|
| Logins simultâneos ao mesmo identificador | Pedidos em paralelo passam todos a verificação do bloqueio antes de a 5.ª falha o ativar: o limite efetivo é "5 + os que chegam ao mesmo tempo" (travado pelo limite de 20/min por IP) |
| Estudante com duas chaves | O email e o nº de estudante têm contadores separados: 10 tentativas por 15 min em vez de 5 |
| Identificador que cresce ao passar a minúsculas (ex.: `İ`) | Um identificador de 254 caracteres assim pode dar 500 em vez de 401 |
| Pesquisa no registo por identificador | `%` e `_` funcionam como curingas (rota só do ADMIN) |

Da revisão final da Fase 3 (efeito pequeno; ficaram para uma próxima passagem):

| Observação | Efeito hoje |
|---|---|
| Pedidos ao Python feitos com as linhas do lote bloqueadas | Com o Python **desligado** nada bloqueia. Se o Python ficar **pendurado** (sem responder), gravar o perfil de um dos ≤ 20 estudantes do lote em curso pode esperar até ~60 s; numa máquina só com CPU, um lote mais lento do que 30 s pode ficar a repetir. Atenuar baixando `app.ia.lote` ou subindo `app.ia.timeout-segundos` |
| Mudar só o nome de um curso ou a área de uma vaga | O valor guardado em `candidatura.compatibilidade` (usado para ordenar) só se atualiza quando o estudante ou a vaga mudam, ou quando alguém abre o detalhe. Diferença máxima: o peso académico (10) |
| Vaga sem área de formação | O alinhamento académico diz "A comparar o curso com a área da vaga." em vez de "a vaga não indica a área" |
| Localização do estudante só "Angola" | Conta como cidade diferente em vez de "não avaliada" |
| Modelo errado no Python | O erro aparece no registo a cada 10 s (sem limitar) |
| Recomendações | Cerca de 3 consultas por vaga candidata (até 100) em cada página; sem cache |
| Serviço Python | Uma chave com caracteres não ASCII dá 500 em vez de 401; `app.ia.lote` acima de 64 não é validado |

## 7.3 Próximas fases

| Fase | O que vai trazer | Decisões em aberto |
|---|---|---|
| 6 — Notificações (frontend) | Sino com a contagem e o SSE, página de avisos, mensagem "Enviado para …" ao criar contas | — |
| 7 B — Histórico do ADMIN | Contas, acessos, falhas de login, emails e empresas por semana/mês | Desenho próprio, depois da 7 A |

## 7.4 Frontend (`../gestao-estagios-fd`)

O frontend tem documentação própria em `../gestao-estagios-fd/docs/`. Estado:

| Fase do frontend | Estado | Entregue |
|---|---|---|
| 1 — Autenticação e fundações | ✅ (2026-10-28) | Angular 22 (Node 22.23.4), CSS próprio + CDK, visual institucional; login, primeiro acesso, alterar senha, registo e ativação de empresa (`/ativar-conta?token=` — o link que este backend gera), casca com menu por papel, página inicial provisória, 404; 94 testes |
| 2 — Estudante | ✅ (A 2026-10-29, B 2026-10-30) | **A:** O meu processo (carimbo e pendências), O meu perfil (ficha + painel lateral; idiomas, competências, CV), Documentos (lista de verificação, envio, rejeição com motivo); regra dos 12 caracteres para gestão e 429. **B:** Vagas (recomendadas com a compatibilidade explicada, todas, pesquisa e filtro locais, candidatar-se), Candidaturas (próximo passo, aceitar/recusar/desistir, histórico, entrevista em `.ics`), pendências da oferta e da entrevista e carimbo "Estágio confirmado"; 240 testes |
| 3 — Coordenação/Admin | A ✅ (2026-11-01) · B (ADMIN) ✅ · C ✅ (2026-11-05) | **A:** painel pelas etapas do ano letivo, validar cartas (V/R), estudantes (lista, registo com ficha de acesso, ficha), cursos, tipos de documento e ano letivo; tema azul do INSUTEC; 324 testes. **Documentos de apoio e estágio externo** (2026-11-01): publicar com destinatários (coordenação) e abrir/descarregar (estudante); pedido de estágio externo do estudante e fila da coordenação (aprovar com orientador, rejeitar); 371 testes. **B:** área do ADMIN — especificação aprovada (2026-11-04, `docs/superpowers/specs/2026-11-04-area-admin-design.md`), backend e frontend feitos (área do ADMIN, 2026-11-04). **C** (2026-11-05): Estágios (todos, sem orientador com atribuição em lote, pedidos de interrupção) e Orientadores (carga, criar, ativar e desativar); 674 testes. As candidaturas vistas pela coordenação ficam para depois. |
| 4 — Empresa e supervisor | A ✅ (2026-11-03) · B ✅ (2026-11-06) · C ✅ (2026-11-06) | **A:** área do supervisor (tema verde-floresta) — Painel, Por validar (fila por dia, lote entre estágios), Os meus estagiários (tarefa e dia especial para vários), página do estágio (Resumo com o horário, Diário, Tarefas, Ficha da empresa com sugestões e impressão no modelo oficial); o orientador ganhou a fila e as ações de grupo nos externos; 578 testes. **B:** área da empresa (o mesmo tema) — Painel A2·2 com o aviso dos pedidos de interrupção e a carga dos supervisores, Estágios, preparação do estágio numa página com blocos e o local num mapa (Leaflet + OpenStreetMap, carregado só quando aparece; rascunho no browser), Resumo com trocar o supervisor, data de fim, horário e pedir a interrupção, Diário e Tarefas só para leitura, Supervisores (senha uma vez e ficha); 736 testes. **C:** vagas e candidaturas da empresa — Vagas com o funil, criar e editar com o anúncio ao lado (críticas confirmadas e comunicadas, histórico), a vaga com separadores por etapa e o painel do candidato (entrevista, oferta, não selecionar, reprovar, CV e documentos); 778 testes |
| 5 — Estágio (estudante e orientador) | A ✅ (2026-11-02) · B ✅ (2026-11-03) | **A:** O meu estágio do estudante — Hoje (Cheguei/Saí com localização, saída esquecida, pedido de interrupção), Diário, Tarefas e Avaliação (relatório final, ficha assinada no externo, pauta); 462 testes. **B:** área do orientador (tema índigo) — Painel (Por validar, Por classificar, Em risco; próximo passo), Os meus estágios, Avaliações e a página do estágio com Resumo, Diário (validar, devolver, falta, em lote), Tarefas e Avaliação (ficha do externo, classificação, nota prevista, fecho, pauta); 524 testes |

Ao concluir cada fase, atualizar esta página e o histórico em [README.md](README.md#histórico-de-alterações).
