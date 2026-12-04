# 1. Visão geral

## O que é

O **Gestão de Estágios INSUTEC** é um sistema para organizar todo o ciclo de um estágio curricular:
desde a criação das contas e do perfil do estudante, passando pelas vagas publicadas pelas empresas,
às candidaturas e à compatibilidade calculada por IA, e (nas próximas fases) ao acompanhamento diário, à avaliação e às métricas.

Este repositório é o **backend**: o "motor" que guarda os dados, aplica as regras e responde aos pedidos.
Não tem ecrãs. Os ecrãs ficam no **frontend** (projeto Angular em `../gestao-estagios-fd`), que fala com
este backend através de uma **API REST** (um conjunto de endereços que aceitam e devolvem dados em JSON).

```mermaid
flowchart LR
    U[Utilizador no browser] --> F[Frontend Angular<br/>gestao-estagios-fd]
    F -- pedidos HTTP + JSON --> B[Backend Spring Boot<br/>este repositório]
    B --> D[(PostgreSQL<br/>dados)]
    B --> S[[Pasta storage/<br/>PDFs enviados]]
    B --> IA[Serviço de IA em Python<br/>gestao-estagios-ia: vetores para a compatibilidade]
```

## Quem usa o sistema (papéis)

Cada conta tem um **papel**, que define o que pode fazer.

| Papel | Quem é na vida real | O que pode fazer hoje | Como a conta é criada |
|---|---|---|---|
| `ADMIN` | Administrador do sistema | Tudo o que a coordenação faz, mais: aprovar empresas, gerir todas as contas, criar contas da coordenação, consultar o registo de acessos, ver o estado da IA | Automaticamente no primeiro arranque (dados do `.env`) |
| `INSTITUICAO` | Coordenação de estágios do INSUTEC | Gerir cursos, orientadores, estudantes, tipos de documento; validar documentos; consultar empresas e candidaturas | Pelo ADMIN |
| `ORIENTADOR` | Docente que acompanha o estágio pela escola | Consultar o perfil, o CV e os documentos dos estudantes; acompanhar os estágios atribuídos e deixar observações | Pela coordenação ou ADMIN |
| `ESTUDANTE` | Estudante finalista | Preencher o perfil, competências, idiomas, CV; enviar documentos; ver vagas e recomendações; candidatar-se e responder a ofertas | Pela coordenação ou ADMIN |
| `EMPRESA` | Responsável de uma empresa parceira | Criar e publicar vagas (com competências e cursos-alvo); criar supervisores; analisar candidaturas, marcar entrevistas e fazer ofertas; definir o plano de atividades de cada estagiário (com modelos reutilizáveis) | Regista-se sozinha, com a senha → ADMIN aprova → entra (sem troca obrigatória) |
| `SUPERVISOR` | Funcionário da empresa que acompanha o estagiário no local | Validar ou devolver os registos diários do estagiário, validar ou rejeitar as atividades do plano que ele entregou, marcar feriados e faltas justificadas | Pela própria empresa |

> **Porquê dois acompanhantes (supervisor + orientador)?** Foi uma decisão de domínio: o supervisor valida as
> atividades diárias no local de trabalho; o orientador acompanha pela escola e valida a avaliação. Na Fase 5 o
> sistema calcula uma nota base automática a partir das atividades e relatórios, e o orientador valida-a.

## Funcionalidades já disponíveis

### Contas e segurança
- Login com **email** ou **número de estudante** e senha.
- Contas criadas por outra pessoa recebem uma **senha temporária** aleatória de 12 caracteres, mostrada uma única vez.
- **Troca de senha obrigatória** no primeiro acesso: até lá, a conta não consegue usar mais nada.
- **Repor senha** (gera nova senha temporária) por quem gere a conta.
- Ativar / desativar contas. Uma conta desativada fica bloqueada **no pedido seguinte**, mesmo com sessão aberta.
- Gestão central de todas as contas pelo ADMIN (listar, filtrar, ativar, desativar).
- **Proteção do login:** bloqueio de 15 minutos após 5 falhas, limite de 20 pedidos por minuto por IP, senha de 12+ caracteres para ADMIN e coordenação, e registo de acessos consultável pelo ADMIN.

### Estrutura académica
- **Cursos** da instituição (criar, editar, ativar, desativar).
- **Orientadores** (criar, listar, pesquisar, ativar, desativar).
- **Estudantes** (registar com curso e ano curricular, editar, pesquisar, ativar, desativar).

### Perfil do estudante
- Resumo, localização, disponibilidade (presencial / remoto / híbrido), LinkedIn, GitHub, idiomas com nível.
- **Competências** com nível de 1 a 5, num catálogo partilhado que evita duplicados ("Spring Boot" = "spring  boot").
- **CV em PDF** (até 5 MB).
- **Percentagem de completude** do perfil e lista do que falta.

### Documentos do estudante
- A coordenação define os **tipos de documento** (ex.: "Declaração de frequência"), cada um obrigatório ou opcional.
- O estudante envia um PDF por tipo; pode substituir enquanto não estiver validado.
- A coordenação tem uma **fila de pendentes** (mais antigos primeiro), **valida em lote** e **rejeita com motivo**.
- O sistema calcula a **situação documental**: se o estudante já pode candidatar-se e se tem tudo validado.

### Empresas e vagas
- Registo público de empresas (com validação do NIF e a **senha escolhida pela empresa**) → aprovação pelo ADMIN → a empresa entra. O link de convite (48 h) fica só para os registos anteriores a 2026-12-04.
- A empresa cria **supervisores** e **vagas** (rascunho → publicada → encerrada).
- Estudantes, coordenação e ADMIN veem as vagas publicadas por empresas aprovadas e ativas.
- A vaga pode indicar **competências** (obrigatórias ou desejáveis, com nível mínimo) e **cursos-alvo**.

### Candidaturas (Fase 2)
- O estudante candidata-se a vagas abertas (máx. **5 candidaturas ativas**, desde que tenha os documentos obrigatórios entregues e nenhum rejeitado).
- A empresa faz a triagem: marca **entrevista**, não seleciona, reprova ou **faz a oferta** com prazo de resposta.
- O estudante **confirma** ou recusa a oferta; ao confirmar, as outras candidaturas são retiradas automaticamente.
- Ofertas fora de prazo expiram sozinhas; vagas cheias ou encerradas fecham as candidaturas pendentes.
- Histórico de cada candidatura; a empresa vê os documentos dos tipos marcados como visíveis.

### Compatibilidade e recomendações (Fase 3)
- Percentagem de **compatibilidade** estudante ↔ vaga em 4 componentes explicados: semelhança semântica do perfil/CV com a vaga (peso 50), competências (30), alinhamento académico (10) e preferências de trabalho (10).
- **Vagas recomendadas** para o estudante e ordenação dos candidatos por compatibilidade para a empresa.
- Os vetores são calculados em segundo plano por um serviço Python; se estiver desligado, o resto do sistema continua a funcionar.

### Estágio e acompanhamento (Fase 4)
- O estágio nasce **sozinho** quando o estudante confirma a oferta; a empresa indica o supervisor, as datas e o horário; a coordenação atribui o orientador.
- **Começa sozinho** na data de início, quando não falta nada (incluindo os documentos validados), e **termina sozinho** no dia seguinte à data de fim.
- O estudante faz um **registo diário** (até 3 dias depois); o supervisor valida ou devolve, um a um ou em lote.
- **Plano de atividades da empresa** (desde 2026-11-15, no lugar das tarefas do supervisor): a empresa define as atividades e os prazos (com modelos), o estagiário entrega cada uma até ao prazo com descrição e anexos (a entrega fica fechada) e o supervisor valida ou rejeita; prazo falhado = não entregue, e só o supervisor dá novo prazo. Sem plano, o estágio não começa.
- O orientador deixa **observações**; a coordenação pode **interromper** o estágio ou responder a pedidos de interrupção.
- **Resumo** com assiduidade, pontualidade, horas e o cumprimento do plano de atividades, que a Fase 5 usa como prova na avaliação.

### Presença (Fase 5A)
- A empresa define o **horário**, a **modalidade** (presencial, híbrido, remoto) e o **local** do estágio; o estágio tem de prever pelo menos **80 horas** (regulamento do INSUTEC).
- O estudante carrega em **"Marcar presença"** e **"Marcar saída"**: a hora vem do servidor e a localização é registada nesse momento.
- O supervisor vê **avisos** (atraso, saída antecipada, fora do local, sem localização…) e decide: valida ou **marca falta**.

### Avaliação (Fase 5B), segundo o regulamento do INSUTEC
- O supervisor preenche a **ficha oficial da empresa** (8 critérios de 1 a 5). O sistema sugere a assiduidade e a pontualidade a partir da presença.
- O estudante entrega o **relatório final** (PDF).
- O orientador classifica os critérios **a) a g)** do art. 5.º. O critério **h)** é a ficha da empresa. A nota final é a média, e o estudante é aprovado com 10 ou mais.
- É preciso ter pelo menos **80 horas** validadas. A coordenação pode **reabrir** uma avaliação fechada.

### Notificações (Fase 6)
- Cada pessoa recebe **avisos na aplicação**, em tempo real, sobre o que lhe diz respeito: entrevista marcada, oferta recebida, estágio iniciado, registo devolvido, nota disponível, vaga alterada, documento novo pedido, entre outros (29 tipos).
- Os avisos que pedem ação ou têm prazo seguem também **por email** (pelo Brevo).
- As **senhas temporárias** e os **links de ativação** das empresas vão por email ao dono; só aparecem no ecrã de quem cria a conta se o email falhar.

## Roteiro por fases

| Fase | Conteúdo | Estado |
|---|---|---|
| 0 | Estabilizar o projeto inicial (fluxo de empresas/vagas, configuração) | ✅ Concluída |
| 1 | Contas e perfis (orientadores, supervisores, cursos, perfil do estudante, documentos) | ✅ Concluída |
| 2 | Candidaturas às vagas | ✅ Concluída |
| 3 | IA em Python: compatibilidade estudante ↔ vaga e recomendações | ✅ Concluída |
| — | Segurança do login (bloqueio, limite por IP, registo de acessos) | ✅ Concluída |
| 4 | Estágio: supervisor + orientador, atividades diárias | ✅ Concluída |
| 5 | Presença (5A) e avaliação segundo o regulamento (5B) | ✅ Concluída |
| 6 | Notificações (na aplicação e por email) | ✅ Concluída no backend (falta o frontend) |
| 7 | Métricas e dashboards | Planeada |

Detalhes e limitações conhecidas em [7. Estado e próximas fases](07-estado-e-proximas-fases.md).
