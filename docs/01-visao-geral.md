# 1. Visão geral

## O que é

O **Gestão de Estágios INSUTEC** é um sistema para organizar todo o ciclo de um estágio curricular:
desde a criação das contas e do perfil do estudante, passando pelas vagas publicadas pelas empresas,
até (nas próximas fases) às candidaturas, ao acompanhamento diário, à avaliação e às métricas.

Este repositório é o **backend**: o "motor" que guarda os dados, aplica as regras e responde aos pedidos.
Não tem ecrãs. Os ecrãs ficam no **frontend** (projeto Angular em `../gestao-estagios-fd`), que fala com
este backend através de uma **API REST** (um conjunto de endereços que aceitam e devolvem dados em JSON).

```mermaid
flowchart LR
    U[Utilizador no browser] --> F[Frontend Angular<br/>gestao-estagios-fd]
    F -- pedidos HTTP + JSON --> B[Backend Spring Boot<br/>este repositório]
    B --> D[(PostgreSQL<br/>dados)]
    B --> S[[Pasta storage/<br/>PDFs enviados]]
    B -. Fase 3 .-> IA[Serviço de IA em Python<br/>compatibilidade e recomendações]
```

## Quem usa o sistema (papéis)

Cada conta tem um **papel**, que define o que pode fazer.

| Papel | Quem é na vida real | O que pode fazer hoje | Como a conta é criada |
|---|---|---|---|
| `ADMIN` | Administrador do sistema | Tudo o que a coordenação faz, mais: aprovar empresas, gerir todas as contas, criar contas da coordenação | Automaticamente no primeiro arranque (dados do `.env`) |
| `INSTITUICAO` | Coordenação de estágios do INSUTEC | Gerir cursos, orientadores, estudantes, tipos de documento; validar documentos; consultar empresas | Pelo ADMIN |
| `ORIENTADOR` | Docente que acompanha o estágio pela escola | Consultar o perfil, o CV e os documentos dos estudantes | Pela coordenação ou ADMIN |
| `ESTUDANTE` | Estudante finalista | Preencher o perfil, competências, idiomas, CV; enviar documentos; ver vagas | Pela coordenação ou ADMIN |
| `EMPRESA` | Responsável de uma empresa parceira | Criar e publicar vagas; criar supervisores | Regista-se sozinha → ADMIN aprova → ativa a conta por convite |
| `SUPERVISOR` | Funcionário da empresa que acompanha o estagiário no local | Por agora só entra e vê o seu perfil (as funções chegam na Fase 4) | Pela própria empresa |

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
- Registo público de empresas (com validação do NIF) → aprovação pelo ADMIN → **link de convite** (48 h) para definir a senha.
- A empresa cria **supervisores** e **vagas** (rascunho → publicada → encerrada).
- Estudantes, coordenação e ADMIN veem as vagas publicadas por empresas aprovadas e ativas.

## Roteiro por fases

| Fase | Conteúdo | Estado |
|---|---|---|
| 0 | Estabilizar o projeto inicial (fluxo de empresas/vagas, configuração) | ✅ Concluída |
| 1 | Contas e perfis (orientadores, supervisores, cursos, perfil do estudante, documentos) | ✅ Concluída |
| 2 | Candidaturas às vagas | ⏳ Próxima |
| 3 | IA em Python: compatibilidade estudante ↔ vaga e recomendações | Planeada |
| 4 | Estágio: supervisor + orientador, atividades diárias | Planeada |
| 5 | Avaliações e documentos do estágio | Planeada |
| 6 | Notificações (na aplicação e por email) | Planeada |
| 7 | Métricas e dashboards | Planeada |

Detalhes e limitações conhecidas em [7. Estado e próximas fases](07-estado-e-proximas-fases.md).
