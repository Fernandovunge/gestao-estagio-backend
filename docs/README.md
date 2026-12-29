# Documentação técnica — Gestão de Estágios INSUTEC (backend)

> **Estado do projeto:** Fases 0 a 4 concluídas (contas, perfis, documentos, candidaturas, compatibilidade e recomendações, estágio e acompanhamento), mais a segurança do login.
> **Última atualização desta documentação:** 2026-10-29 · commit de referência `c2a84ed`.

Esta pasta descreve o que já está feito no backend: como está organizado, porque se escolheu cada peça,
como os pedidos são processados e como testar cada rota, passo a passo.
Foi escrita para ser lida também por quem **não é programador**: os termos técnicos estão explicados no
[glossário](08-glossario.md).

## Por onde começar

| Quero… | Ler |
|---|---|
| Perceber o que o sistema faz e quem o usa | [1. Visão geral](01-visao-geral.md) |
| Saber que tecnologias se usam e **porquê** | [2. Tecnologias e decisões](02-tecnologias-e-decisoes.md) |
| Perceber como o código está organizado | [3. Arquitetura](03-arquitetura.md) |
| Perceber o que acontece quando alguém faz um pedido | [4. Fluxos de processamento](04-fluxos.md) |
| Instalar e arrancar a aplicação | [5. Instalação e configuração](05-instalacao-e-configuracao.md) |
| Testar a API (manual e automaticamente) | [6. Testes](06-testes.md) e [Guia da API](api/README.md) |
| Saber o que falta e o que tem limitações conhecidas | [7. Estado, limitações e próximas fases](07-estado-e-proximas-fases.md) |
| Perceber uma palavra técnica | [8. Glossário](08-glossario.md) |

## Guia da API (uma página por módulo)

Cada página indica, para cada rota: **verbo HTTP**, **endereço**, **quem pode usar**, **dados a enviar**
(com regras de cada campo), **resposta esperada**, **erros possíveis** e **como testar**.

| Módulo | Página |
|---|---|
| Como testar, autenticação, erros e paginação | [api/README.md](api/README.md) |
| Login e troca de senha | [api/autenticacao.md](api/autenticacao.md) |
| O meu perfil (`/api/me`) | [api/me.md](api/me.md) |
| Gestão central de contas (admin) | [api/contas.md](api/contas.md) |
| Cursos | [api/cursos.md](api/cursos.md) |
| Orientadores | [api/orientadores.md](api/orientadores.md) |
| Estudantes (coordenação) | [api/estudantes.md](api/estudantes.md) |
| Perfil, competências e CV do estudante | [api/perfil-estudante.md](api/perfil-estudante.md) |
| Tipos de documento, envio e validação | [api/documentos.md](api/documentos.md) |
| Empresas e convites | [api/empresas.md](api/empresas.md) |
| Supervisores | [api/supervisores.md](api/supervisores.md) |
| Vagas | [api/vagas.md](api/vagas.md) |
| Candidaturas | [api/candidaturas.md](api/candidaturas.md) |
| Compatibilidade, recomendações e IA | [api/ia.md](api/ia.md) |
| Avaliação do estágio | [api/avaliacoes.md](api/avaliacoes.md) |
| Estágio e acompanhamento | [api/estagios.md](api/estagios.md) |
| Plano de atividades | [api/atividades.md](api/atividades.md) |
| Segurança: registo de acessos (ADMIN) | [api/seguranca.md](api/seguranca.md) |

## Outros documentos do projeto

- [Especificação da Fase 1](superpowers/specs/2026-10-27-fase1-contas-perfis-design.md) — o desenho aprovado antes de implementar.
- [Plano de implementação da Fase 1](superpowers/plans/2026-10-27-fase1-contas-perfis.md) — as tarefas em que a fase foi dividida.
- [Especificação da Fase 3](superpowers/specs/2026-10-27-fase3-compatibilidade-ia-design.md) e [plano](superpowers/plans/2026-10-27-fase3-compatibilidade-ia.md) — compatibilidade e recomendações.
- Serviço Python: `../gestao-estagios-ia` (README próprio).
- [`rotas.md`](../rotas.md) — guia rápido de rotas (resumo; o detalhe está em [`api/`](api/README.md)).

## Como manter esta documentação

A documentação acompanha o código. Ao terminar cada fase (ou cada funcionalidade relevante):

1. **Rotas novas ou alteradas** → atualizar a página do módulo em `api/` (ou criar uma nova e ligá-la na tabela acima e em [api/README.md](api/README.md)).
2. **Tabelas novas** (nova migration `V11__…`) → atualizar o modelo de dados em [3. Arquitetura](03-arquitetura.md#36-modelo-de-dados).
3. **Nova biblioteca ou decisão importante** → acrescentar uma linha em [2. Tecnologias e decisões](02-tecnologias-e-decisoes.md), sempre com o **porquê**.
4. **Novo fluxo de negócio** (ex.: candidatura) → descrevê-lo em [4. Fluxos](04-fluxos.md).
5. **Fase concluída** → mudar o estado em [7. Estado e próximas fases](07-estado-e-proximas-fases.md) e registar no [histórico](#histórico-de-alterações) abaixo.
6. Atualizar a data e o commit de referência no topo deste ficheiro.

Regra prática: **se a mudança altera o que alguém envia ou recebe da API, a documentação muda no mesmo commit.**

## Histórico de alterações

| Data | Fase | O que mudou na documentação |
|---|---|---|
| 2026-10-27 | 0 + 1 | Primeira versão: arquitetura, decisões, fluxos, guia completo da API e testes. |
| 2026-10-27 | 1 | Empresas: email repetido passa a 409 (como o NIF); mensagens de validação indicam o campo; reativar a empresa reativa a conta do responsável que já tinha definido a senha (migration V11). Removidas as três linhas correspondentes de 07. |
| 2026-10-27 | 1 | Rota inexistente dá 404 também sem token; `senhaAtual` sem mínimo e mensagens corrigidas; `PUT` de estudantes e cursos mantém os campos opcionais omitidos (sigla `""` retira-a). 07 fica sem inconsistências pendentes. |
| 2026-10-27 | 2 | Fase 2 (candidaturas): nova página [api/candidaturas.md](api/candidaturas.md); `visivelParaEmpresa` nos tipos de documento; V12 no modelo de dados; fluxo da candidatura em 04; decisões em 02; estado em 07. Depois da revisão: ofertas vencidas libertam o lugar ao aprovar; conflito de bloqueio dá 409; e2e com confirmações simultâneas. |
| 2026-10-27 | 3 | Fase 3 (compatibilidade e recomendações): nova página [api/ia.md](api/ia.md); competências e cursos-alvo em [vagas](api/vagas.md); `aceitaDeslocar` no perfil; `ordenar=compatibilidade` nas candidaturas; V13 no modelo de dados; serviço Python em 02, 03 e 05; fluxo dos vetores em 04; estado em 07. |
| 2026-10-28 | Frontend 1 | Estado do frontend (autenticação e fundações) em [07](07-estado-e-proximas-fases.md#74-frontend-gestao-estagios-fd). Sem alterações à API. |
| 2026-10-29 | Segurança | Segurança do login: nova página [api/seguranca.md](api/seguranca.md); bloqueio, 429 e regra dos 12 caracteres em [autenticacao](api/autenticacao.md); V14 e proteção do login em 03; decisões em 02; fluxo do login em 04; `app.seguranca` e proxy em 05; TOTP e rede INSUTEC como melhorias em 07. |
| 2026-10-29 | 4 | Fase 4 (estágio e acompanhamento): nova página [api/estagios.md](api/estagios.md); criação do estágio e regra nova em [candidaturas](api/candidaturas.md); V15 e módulo `estagios/` em 03; decisões em 02; ciclo do estágio em 04; `app.estagios` em 05; e2e-fase4 e espera pelo admin inicial em 06; estado em 07; papéis e roteiro em 01. |
| 2026-10-31 | 5A | Presença: "Cheguei"/"Saí", horário, modalidade e local, avisos e "Marcar falta" em [api/estagios.md](api/estagios.md); decisões D4–D9 com as alternativas em 02; V19 em 03; fluxo da presença em 04; tolerância e 80 h em 05; e2e-fase5a e base de testes à parte em 06; estado em 07; visão geral em 01. |
| 2026-10-31 | 5B | Avaliação: nova página [api/avaliacoes.md](api/avaliacoes.md); decisões D1–D3 e D10–D14 com as alternativas em 02; V20 e módulo `avaliacao/` em 03; fluxo da avaliação em 04; `app.avaliacao` e 10 MB em 05; e2e-fase5b em 06; estado em 07; visão geral e roteiro em 01. |
| 2026-10-29 | Revisão | Visão geral (01) atualizada com as Fases 2, 3 e a segurança do login; roteiro com a Fase 4 em curso; migrations V1–V14 na estrutura de pastas (03); tabela de estado em 07 corrigida. |
| 2026-10-29 | Frontend 2 (A) | Entrega A da área do estudante em [07](07-estado-e-proximas-fases.md#74-frontend-gestao-estagios-fd). Sem alterações à API. |
| 2026-10-30 | Frontend 2 (B) | Entrega B da área do estudante (vagas e candidaturas) em [07](07-estado-e-proximas-fases.md#74-frontend-gestao-estagios-fd). Sem alterações à API. |
| 2026-11-02 | Correções do estágio externo | NIF com o formato do registo das empresas; aviso do NIF com o estado do registo; pesquisa de empresas sem as externas; fila dos documentos com prioridade para o estágio externo aprovado; vagas de volta depois de concluir o estágio externo; acompanhamento no histórico; pedidos simultâneos dão 422; `.docx`/PDF com tipo genérico aceites pelo conteúdo; V14 em 03. |
| 2026-11-01 | Documentos de apoio e estágio externo | Novas [api/documentos-apoio.md](api/documentos-apoio.md) e [api/estagios-externos.md](api/estagios-externos.md); orientador no externo em [api/estagios.md](api/estagios.md); ficha assinada em [api/avaliacoes.md](api/avaliacoes.md); V13 e módulos `apoio/`, `externos/` em 03; fluxo 4.6.6 em 04; e2e-externo em 06; estado em 07. |
| 2026-11-01 | Migrações | Reescritas de raiz em português, uma por módulo (V1–V12); `papeis` → `papel`, `convites_empresas` → `convite_empresa`, `user_agent` → `navegador`; tabela em [03](03-arquitetura.md#36-modelo-de-dados). As bases foram recriadas. |
| 2026-11-01 | 3 (coordenação) | V17/V18, [api/anos-letivos.md](api/anos-letivos.md), [api/painel.md](api/painel.md), Parte 4 de [api/documentos.md](api/documentos.md) (declarações do INSUTEC enviadas pelo estudante, sem validação); estado e próximos passos em 07. |
| 2026-11-04 | 6 — Notificações (backend) | Nova [api/notificacoes.md](api/notificacoes.md) (rotas, SSE, catálogo, credenciais por email, configuração do Gmail); `credenciaisEnviadas` em contas, orientadores, supervisores, estudantes e empresas; decisões da Fase 6 em 02; módulo `notificacao/` e V15 em 03; fluxo 4.6.7 em 04; variáveis `MAIL_*` em 05; e2e-fase6 em 06; estado e limitações em 07. |
| 2026-11-04 | Área do ADMIN (backend) | Nova [api/painel-admin.md](api/painel-admin.md); criar ADMIN, campos novos, proteção com pedidos simultâneos e link de redefinição em [api/contas.md](api/contas.md); `redefinir-senha` em [api/autenticacao.md](api/autenticacao.md); bloqueios em [api/seguranca.md](api/seguranca.md); campos novos em [api/empresas.md](api/empresas.md); decisões em 02; V16 em 03; fluxo 4.6.8 em 04; e2e-admin em 06; estado em 07. |
| 2026-11-05 | Email pelo Brevo | [api/notificacoes.md](api/notificacoes.md), [05](05-instalacao-e-configuracao.md), [02](02-tecnologias-e-decisoes.md), [04](04-fluxos.md): o email passa a sair pelo Brevo (login e chave SMTP, remetente confirmado obrigatório); o Gmail fica como alternativa. Sem mudanças no código |
| 2026-11-10 | 7 A — Estatísticas do ano letivo (backend) | Nova [api/estatisticas.md](api/estatisticas.md) (rota, campos e regras de cálculo); [02](02-tecnologias-e-decisoes.md) (decisões), [03](03-arquitetura.md), [07](07-estado-e-proximas-fases.md); e2e `scripts/e2e-estatisticas.sh` |
| 2026-11-11 | Aviso de documento pedido | [api/notificacoes.md](api/notificacoes.md): novo aviso `DOCUMENTO_PEDIDO` quando um tipo passa a obrigatório (email só a quem tem o estágio em preparação); e2e-fase6 com os passos novos |
| 2026-11-12 | A quem se aplica um documento | [api/documentos.md](api/documentos.md) (campo `aplicaA`, tabela por fase, V18), [api/notificacoes.md](api/notificacoes.md) (aviso só a quem se aplica, sem repetir, ao alargar) |
| 2026-11-15 | Plano de atividades da empresa (backend) | Nova [api/atividades.md](api/atividades.md) (modelos, plano, entrega fechada, Validar/Rejeitar, novo prazo, prazos automáticos); [api/estagios.md](api/estagios.md) (tarefas saem, pendência nova, `tarefaIds` ignorado, risco `ATIVIDADES`, resumo); [api/notificacoes.md](api/notificacoes.md) (6 avisos novos, `TAREFA_NOVA` sai); [api/avaliacoes.md](api/avaliacoes.md) (prova na ficha); orientador no externo em [api/estagios-externos.md](api/estagios-externos.md); papéis e roteiro em 01; decisão em 02; V17–V19 em 03; fluxo em 04; prazos e 31MB em 05; e2e-plano em 06; estado em 07. |
| 2026-11-16 | Alertas de falhas para o ADMIN (backend) | Nova [api/falhas.md](api/falhas.md); [api/painel-admin.md](api/painel-admin.md) (`falhasEmAberto`); [api/notificacoes.md](api/notificacoes.md) (`FALHA_SISTEMA`); decisões em 02; V20 em 03; fluxo 4.6.9 em 04; estado em 07; e2e-admin com os passos das falhas |
| 2026-11-16 | Plano de atividades ajustado (backend) | [api/atividades.md](api/atividades.md) (Plano Base, cabeçalho do plano, formalização e justificação, tarefas, estados novos com etiquetas, pedir correções e nova versão, resumo); [api/vagas.md](api/vagas.md) (`plano-base`, `planoBase`); [api/notificacoes.md](api/notificacoes.md) (`ATIVIDADE_CORRECAO`, textos novos); decisões em 02; V21 em 03; fluxo 4.6.10 em 04; estado em 07; e2e-plano com a secção 6 |
| 2026-11-17 | Plano de atividades ajustado (frontend) | Estado em 07 (os ecrãs; o contrato da API não mudou) |
| 2026-11-17 | Documentos centralizados (frontend) | Estado em 07 (uma só área Documentos por papel; a API não mudou) |
| 2026-11-20 | Senhas fortes | [api/autenticacao.md](api/autenticacao.md) (secção Senha forte e erros de `alterar-senha`); [api/empresas.md](api/empresas.md) (`definirSenha`); decisão em 02 |
| 2026-11-20 | Plano só depois da formalização | [api/atividades.md](api/atividades.md) (quem vê o plano; modelo sem descrição); [api/vagas.md](api/vagas.md) (`planoBase` só para a empresa, já não crítico); [api/notificacoes.md](api/notificacoes.md); V22 em 03; decisões em 02; estado em 07 (V23 apaga os avisos antigos do plano; próxima migração V24) |
| 2026-11-21 | Edição de dados e atributos novos | [api/supervisores.md](api/supervisores.md), [api/orientadores.md](api/orientadores.md), [api/estudantes.md](api/estudantes.md), [api/empresas.md](api/empresas.md), [api/contas.md](api/contas.md) (email por link), [api/me.md](api/me.md) (os meus dados), [api/estagios.md](api/estagios.md) (contactos), [api/vagas.md](api/vagas.md) (website); V24 em 03; decisões em 02; estado em 07 (próxima V25); e2e-dados em 06 |
| 2026-11-21 | Testes isolados da base de desenvolvimento | [06-testes.md](06-testes.md) (todos os `@SpringBootTest` com base temporária; guarda `TestesUsamBaseTemporariaTest`) |
| 2026-11-24 | 7 B | Histórico do ADMIN: rota `GET /api/painel/admin/historico` em [api/painel-admin.md](api/painel-admin.md); V27 (`historico_mes`) em 03; decisões em 02; estado em 07 (a 7 B sai das próximas fases). |
| 2026-11-25 | Estágio interrompido | [api/candidaturas.md](api/candidaturas.md) (`estagioInterrompido`, `motivoInterrupcao`, `interrompidoEm`); V28 em 03; decisão em 02; estado em 07 (próxima V29) |
| 2026-12-04 | Senha no registo da empresa | [api/empresas.md](api/empresas.md) (`senha` no registo, aprovação com `contaAtiva`, convite só nos registos antigos); [api/contas.md](api/contas.md) (ativar a conta de uma empresa por aprovar dá 422); fluxo 4.3 em 04; visão geral em 01; decisão em 02; estado em 07 |
| 2026-12-04 | Relatórios, passo 1 | Nova [api/relatorios.md](api/relatorios.md) (relatório da empresa em PDF e Excel) e entrada no índice; OpenHTMLtoPDF, FastExcel e decisões em 02; V29 e pasta `relatorios/` em 03; fluxo 4.6.11 em 04; `RELATORIO_EMITIDO` em [api/seguranca.md](api/seguranca.md); estado em 07 (próxima V30); e2e `scripts/e2e-relatorios.sh` |
| 2026-12-04 | Relatórios, passo 2 | Envio semanal em [api/relatorios.md](api/relatorios.md#envio-semanal-por-email-passo-2) (regras, rotas da preferência, email, fiabilidade); `RELATORIO_SEMANAL` em [api/notificacoes.md](api/notificacoes.md) e [api/falhas.md](api/falhas.md); decisões em 02; V30 em 03; fluxo em 04; estado em 07 (próxima V31); e2e-relatorios com a preferência |
| 2026-12-04 | Relatórios, passo 3a | Relatórios da coordenação (pauta, mapa, sem estágio) em [api/relatorios.md](api/relatorios.md#relatórios-da-coordenação-passos-3a-3b-e-3c) (rota, erros, regras de dados); decisões em 02; pasta `coordenacao/` em 03; fluxo em 04; estado em 07 (próxima V31); e2e-relatorios com a coordenação |
| 2026-12-04 | Relatórios, passo 3b | Taxa, horas, entidades, documentação e declaração de orientação em [api/relatorios.md](api/relatorios.md#relatórios-da-coordenação-passos-3a-3b-e-3c) (regras de dados, rota da declaração e erros); decisões em 02; fluxo da declaração em 04; estado em 07; e2e-relatorios com os novos relatórios (41 passos) |
| 2026-12-04 | Relatórios — camadas | Pasta `relatorios/` reorganizada (controller, service, repository, documento, modelo, dto; SQL só nos repositórios) em 03; decisão em 02; participantes dos fluxos de relatórios em 04; estado em 07. Sem mudança de comportamento nem de rotas |
| 2026-12-04 | Relatórios, passo 3c | Relatórios mensais (geral, estudantes, orientadores) e o parâmetro `mes` em [api/relatorios.md](api/relatorios.md#relatórios-mensais-passo-3c) (rota, erros, regras de dados); decisões em 02 (período mensal, limites das pendências e das situações); fluxo em 04; estado em 07; e2e-relatorios com os mensais (49 passos) |
| 2026-12-05 | Relatórios — correções | Em [api/relatorios.md](api/relatorios.md): números em algarismos; pendências da empresa contadas até à emissão; aviso semanal "segue por email" e desligar retira o da fila; mapa de um ano passado com o pedido externo pendente no fim do ano e nota sobre os documentos; horas com cumprimento até 100 % e interrompido sem vermelho; sem o aviso da letra Symbol no log |
| 2026-12-05 | Vagas com os lugares ocupados | Uma vaga com todos os lugares ocupados (ofertas por responder e confirmações) ou fora do prazo deixa de aparecer em `GET /api/vagas` e nas recomendações, e a candidatura dá 422 `Esta vaga já não tem lugares disponíveis.`: [api/vagas.md](api/vagas.md), [api/candidaturas.md](api/candidaturas.md), [api/ia.md](api/ia.md), fluxo em 04 |
| 2026-12-05 | Relatório da empresa por área | Secção "Estagiários por área de estágio" (em preparação, em curso e terminados no período; vaga e departamento) em vez do acompanhamento só dos em curso; área nas vagas abertas: [api/relatorios.md](api/relatorios.md) |
| 2026-12-05 | Relatório da empresa: uma só tabela | A secção 3 passa a "Estagiários e áreas de estágio": uma tabela com a área em coluna, em vez de uma tabela por área: [api/relatorios.md](api/relatorios.md) |
| 2026-12-06 | Carta de estágio digital | Nova [api/cartas.md](api/cartas.md) e entrada no índice; decisões em 02; pasta `cartas/` e V31 em 03; fluxo 4.6.12 em 04; estado em 07 (próxima V32); e2e `scripts/e2e-cartas.sh` |
| 2026-12-08 | Estatísticas da empresa | `GET /api/relatorios/empresa/estatisticas` (os dados do relatório da empresa em JSON, sem registo de emissão) em [api/relatorios.md](api/relatorios.md); estado em 07 |
| 2026-12-08 | Competência escrita à mão na vaga | `POST /api/competencias` (só EMPRESA; reaproveita a do catálogo com o mesmo nome) em [api/perfil-estudante.md](api/perfil-estudante.md); estado em 07 |
| 2026-12-09 | Modelo da carta editado na folha | `GET /api/cartas/configuracao/carimbo` · `/logotipo` e `textoInicial`/`instituicao` na configuração, em [api/cartas.md](api/cartas.md); estado em 07 |
| 2026-12-09 | Estágio em tempo real para o estudante | Evento `estagio` no fluxo e avisos ao estudante do orientador e do supervisor em [api/notificacoes.md](api/notificacoes.md); arranque logo a seguir à última atribuição em 02 e 04; estado em 07 |
| 2026-12-09 | Menos campos em cada atividade | V32 sem `objetivo` nas atividades e sem `responsavel` no Plano Base, em [api/atividades.md](api/atividades.md); decisão em 02; estado em 07 (próxima V33) |
| 2026-12-10 | Compatibilidade em três fases | Três fases, critérios CC01–CC05, fórmula, explicações e sugestões em [api/ia.md](api/ia.md) (com um exemplo completo) e `GET /api/areas-interesse`; requisitos obrigatórios em [api/vagas.md](api/vagas.md); `areasInteresse` em [api/perfil-estudante.md](api/perfil-estudante.md); `elegivel` e o 422 em [api/candidaturas.md](api/candidaturas.md); decisões em 02; V33 em 03; fluxo em 04; estado em 07 (próxima V34) |
| 2026-12-10 | Compatibilidade mais realista | Sem repartição de pesos: o que falta conta 0 e a semelhança só conta com texto do estudante, em [api/ia.md](api/ia.md); decisão em 02; V34 em 03; estado em 07 (próxima V35) |
| 2026-12-11 | Diário | `api/atividades.md`: tarefas feitas em cada dia (`GET /api/estagios/{id}/tarefas-feitas`). 07: diário mais simples (tarefas no dia, "Validar a semana" sem avisos, falta confirmada e não no dia de hoje em aberto). |
| 2026-12-12 | Só um CV conta | Verificação «parece um CV?» em [api/ia.md](api/ia.md#só-um-cv-conta); `cvEstado` em [api/perfil-estudante.md](api/perfil-estudante.md); decisão em 02; V35 em 03; fluxo em 04; estado em 07 (próxima V36) |
| 2026-12-12 | Candidaturas fechadas recalculadas | Todas as candidaturas acompanham os dados atuais, em [api/ia.md](api/ia.md); serviço de IA antigo deixa o CV pendente; decisões em 02; V36 em 03; fluxo em 04; estado em 07 (próxima V37) |
| 2026-12-13 | Validação de campos mais rigorosa | Regras de nomes, emails, turma, localização, resumo, n.º de estudante, competências, cargos, setores, parentesco, departamento, formação e área em 02; [api/estudantes.md](api/estudantes.md) e [api/empresas.md](api/empresas.md) atualizados |
| 2026-12-16 | Compatibilidade mais rápida depois de alterar o perfil | Cálculo imediato e perfil à frente na fila, vetor anterior serve entretanto, `aAtualizar` e evento SSE `compatibilidade` em [api/ia.md](api/ia.md) e [api/notificacoes.md](api/notificacoes.md); decisão em 02; classes em 03; fluxo em 04 |
| 2026-12-16 | Avaliação | Externos sem ficha da empresa: `api/avaliacoes.md` (secção do externo reescrita, regra 2 do fecho, devolução do relatório), `api/estagios-externos.md` e 07. |
| 2026-12-16 | Sessão | O token passa a valer 1 h 30 (5400 s): `app.jwt.expiracao` em application.yaml, [api/autenticacao.md](api/autenticacao.md), 02 e glossário. O frontend segue o valor devolvido no login. |
| 2026-12-20 | Painel clicável | Filtros `cursoId`, `ativos`, `aptos` e `termo` em [`GET /api/estudantes`](api/estudantes.md); vários `estado`, `cursoId`, `de` e `ate` em [`GET /api/candidaturas`](api/candidaturas.md); `tipo`, `semInterrompidos`, `de` e `ate` em [`GET /api/estagios`](api/estagios.md); no [painel](api/painel.md), `estagios` conta todos os estágios do ano (internos e externos incluídos) e chega `estagiosPorTipo`; decisões em 02. |
| 2026-12-22 | Hoje e Estatísticas | `GET /api/estatisticas/coordenacao` traz `estudantesPorEmpresa`, `outrasEmpresas`, `outrosEstudantes` e `melhorDesempenho` do ano escolhido; `GET /api/painel/coordenacao/empresas` aceita `anoLetivoId` ([api/estatisticas.md](api/estatisticas.md)). |
| 2026-12-22 | Listas com cartões | Estágios: `anoLetivoId` e `GET /api/estagios/contagens`, `notaFinal` na lista ([api/estagios.md](api/estagios.md)); candidaturas: `termo`, `empresaId`, `anoLetivoId` e `GET /api/candidaturas/contagens` ([api/candidaturas.md](api/candidaturas.md)); empresas: `GET /api/empresas/coordenacao` com os números do ano e `/contagens` ([api/empresas.md](api/empresas.md)). Cada contagem corre a lista com o filtro do cartão: igual à lista. |
| 2026-12-21 | Percurso dos estudantes | **V38**: o ano letivo fica só com o Registo e as Candidaturas e ganha `notasFechadasAte` ([api/anos-letivos.md](api/anos-letivos.md)); `percurso` e `prazo` por prazos comuns no [painel](api/painel.md); filtros `semCandidatura`/`aCandidatar` em [estudantes](api/estudantes.md) e `avaliacao`/`ultimo` em [estagios](api/estagios.md); o relatório Sem estágio alerta depois do fim das Candidaturas ([api/relatorios.md](api/relatorios.md)); decisão em 02; V38 em 03; fluxo em 04; estado em 07. |
| 2026-12-21 | Painel E4 | Meta de colocação no ano letivo e limite de estagiários por orientador (**V37**, [api/anos-letivos.md](api/anos-letivos.md), [api/instituicao.md](api/instituicao.md)); filtros `comEstagio`/`semEstagio` em [estudantes](api/estudantes.md) e `empresaId`/`aDecorrer` em [estagios](api/estagios.md); números novos do [painel](api/painel.md) (resumo, prazo, colocação por curso, empresas, orientadores, melhor desempenho); decisões em 02; V37 em 03; fluxo em 04; estado em 07. |
| 2026-12-29 | Logótipo da instituição | **V39**; `GET /api/publico/identidade`, `GET /api/publico/logotipo`, `PUT`/`DELETE /api/instituicao/logotipo` em [api/instituicao.md](api/instituicao.md#logótipo); a configuração da carta deixa de ter logótipo ([api/cartas.md](api/cartas.md)); estado em 07. |
| 2026-12-29 | Dados da instituição | **V40**; `GET /api/publico/identidade` com nome, sigla e contactos; `PUT /api/admin/instituicao` e `PUT /api/instituicao/contactos` em [api/instituicao.md](api/instituicao.md#dados-da-instituição); o admin encontra a instituição sem depender da sigla; estado em 07. |
| 2026-12-29 | Remover o carimbo | `DELETE /api/cartas/configuracao/carimbo` em [api/cartas.md](api/cartas.md): tira o carimbo; as cartas seguintes saem sem ele. |
