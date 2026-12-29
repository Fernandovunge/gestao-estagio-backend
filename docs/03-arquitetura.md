# 3. Arquitetura

## 3.1 Visão de alto nível

O backend é um **monólito modular**: uma única aplicação Spring Boot, dividida por dentro em módulos de negócio.
Cada módulo tem a mesma estrutura em camadas.

```mermaid
flowchart TB
    subgraph Cliente
        FE[Frontend Angular / Postman / curl]
    end
    subgraph Backend[Backend Spring Boot]
        direction TB
        SEC[Camada de segurança<br/>CORS · JWT · conta ativa · senha trocada]
        CTRL[Controllers<br/>rotas · @PreAuthorize · @Valid]
        SRV[Services<br/>regras de negócio · @Transactional]
        REP[Repositories<br/>Spring Data JPA]
        ERR[ErroApiHandler<br/>exceções → JSON]
        ARM[ArmazenamentoFicheiros]
    end
    DB[(PostgreSQL + pgvector)]
    IA[[Serviço Python gestao-estagios-ia<br/>127.0.0.1:8001 · vetores · texto do CV]]
    DISK[[Disco: STORAGE_DIR]]

    FE -->|HTTP JSON / multipart| SEC --> CTRL --> SRV --> REP --> DB
    SRV --> ARM --> DISK
    JOB[Tarefa em segundo plano<br/>ProcessadorVetoresJob] -->|HTTP + X-Chave-Servico| IA
    JOB --> DB
    CTRL -.erro.-> ERR
    SRV -.erro.-> ERR
    ERR -.resposta de erro.-> FE
```

### O que faz cada camada

| Camada | Responsabilidade | Não deve |
|---|---|---|
| **Segurança** (`config/SecurityConfig`) | Validar o token, a troca de senha e a conta ativa antes de o pedido chegar ao código | Conhecer regras de negócio |
| **Controller** | Definir a rota e o verbo, exigir o papel (`@PreAuthorize`), validar o formato (`@Valid`), chamar o serviço e escolher o código HTTP | Aceder à base de dados diretamente |
| **DTO** (`dto/`) | Formato do que entra (`…Request`) e do que sai (`…Response`) | Ter lógica |
| **Service** | Regras de negócio, permissões finas (ex.: "só a empresa dona"), transações | Saber de HTTP (exceto devolver ficheiros) |
| **Entity** (`entity/`) | Representar uma tabela | Ser devolvida diretamente na API |
| **Repository** | Consultas à base de dados | Ter regras de negócio |

## 3.2 Estrutura de pastas

```
gestao-estagios/
├── pom.xml                       Dependências e build (Maven)
├── mvnw, mvnw.cmd                Maven wrapper (não precisa de Maven instalado)
├── .env.example                  Modelo das variáveis de ambiente (copiar para .env)
├── rotas.md                      Guia rápido de rotas
├── docs/                         Esta documentação + especificações e planos
├── scripts/
│   ├── e2e-fase1.sh              Teste de ponta a ponta da Fase 1 (base temporária)
│   └── verificar-esquema.sh      Confirma que as migrations aplicam numa base vazia
├── storage/                      PDFs enviados (criado em execução; fora do git)
└── src/
    ├── main/
    │   ├── java/com/insutec/gestao_estagios/
    │   │   ├── GestaoEstagiosApplication.java   Ponto de arranque
    │   │   ├── config/           Segurança, JWT, CORS, criação do admin inicial
    │   │   ├── shared/
    │   │   │   ├── exception/    Exceções de negócio + ErroApiHandler (formato dos erros)
    │   │   │   ├── seguranca/    UsuarioAtual (quem está autenticado), GeradorSenhaTemporaria
    │   │   │   └── armazenamento/ Guardar/ler/apagar PDFs, validador de PDF, entidade Ficheiro
    │   │   ├── identity/         Utilizadores, papéis, login, troca/reposição de senha, gestão de contas
    │   │   ├── seguranca/        Bloqueio por falhas, limite por IP (429), registo de acessos (ADMIN)
    │   │   ├── avaliacao/        Fase 5B: ficha da empresa, relatórios, classificação a)–h), fecho e reabertura
    │   │   ├── anoletivo/        Fase 3: calendário do ano letivo (etapas, etapa atual)
    │   │   ├── apoio/            Documentos de apoio da coordenação (PDF/Word, destinatários)
    │   │   ├── externos/         Estágio externo: pedido do estudante e aprovação pela coordenação
    │   │   ├── painel/           Fase 3: resumo do painel da coordenação (consultas agregadas)
    │   │   ├── estatisticas/     Fase 7 A: estatísticas do ano letivo (JdbcTemplate, uma consulta por bloco)
    │   │   ├── relatorios/       Relatórios em PDF (XHTML → OpenHTMLtoPDF) e Excel (FastExcel): controller/, service/ (regras e contas), repository/ (todo o SQL, JdbcTemplate), documento/ (HTML, PDF, Excel), modelo/, dto/
    │   │   ├── cartas/           Carta de estágio digital: coordenadores de curso, configuração, pedidos, emissão (PDF com QR, selo PAdES opcional), verificação pública e a consulta só de leitura do coordenador de curso
    │   │   ├── estagios/         Fase 4: estágio, registo diário, dias especiais, plano de atividades (modelos, entregas, decisão, prazos), observações, resumo, transições automáticas
    │   │   ├── instituicao/      Instituição (INSUTEC)
    │   │   ├── cursos/           Cursos da instituição
    │   │   ├── orientadores/     Docentes orientadores
    │   │   ├── estudantes/       Registo, perfil, idiomas, competências do estudante, CV, completude
    │   │   ├── competencias/     Catálogo de competências + normalização
    │   │   ├── documentos/       Tipos de documento, envio, validação, situação documental
    │   │   ├── empresas/         Registo, aprovação, convites, ativação
    │   │   ├── supervisores/     Supervisores da empresa
    │   │   ├── vagas/            Vagas de estágio
    │   │   ├── notificacao/      Fase 6: avisos (sino), tempo real (SSE), email (fila e credenciais), ouvintes dos eventos
    │   │   └── perfil/           /api/me (dados do utilizador autenticado)
    │   └── resources/
    │       ├── application.yaml  Configuração (lê valores do .env)
    │       └── db/migration/     V1 … V16 (esquema da base, Flyway)
    └── test/java/…               Testes unitários com JUnit 5 + Mockito
```

Cada módulo de negócio segue o mesmo padrão:

```
estudantes/
├── controller/   EstudanteController            → rotas /api/estudantes/...
├── dto/          ResgistroEstudanteRequest, PerfilEstudanteResponse, ...
├── entity/       Estudante, EstudanteIdioma, EstudanteCompetencia, enums
├── repository/   EstudanteRepository
└── service/      EstudanteService, PerfilEstudanteService, CvService, ...
```

## 3.3 Mapa de módulos e dependências

```mermaid
flowchart LR
    identity --> shared
    cursos --> identity
    orientadores --> identity
    estudantes --> identity & cursos & competencias & documentos & shared
    documentos --> identity & estudantes & shared
    empresas --> identity
    supervisores --> empresas & identity
    vagas --> empresas
    perfil --> estudantes & orientadores & supervisores & empresas
    candidaturas --> vagas & estudantes & documentos & empresas & identity
    vagas --> candidaturas
    ia --> estudantes & vagas & cursos & candidaturas & shared
    estudantes & vagas & cursos & candidaturas --> ia
    estagios --> candidaturas & estudantes & empresas & supervisores & orientadores & documentos & identity
    avaliacao --> estagios & empresas & shared
    estagios --> avaliacao
    candidaturas & ia --> estagios
    notificacao --> candidaturas & estagios & avaliacao & documentos & empresas & externos & identity
    identity & estudantes & empresas & orientadores & supervisores -. controllers .-> notificacao
```

- **`identity/ContaService`** é o ponto único de criação de contas com senha temporária. É usado pelos estudantes, orientadores, supervisores e pelas contas da coordenação.
- **`ContaService.instituicaoDoAutor`** decide em nome de que instituição se cria um registo: a do utilizador (se for da coordenação) ou o INSUTEC (se for ADMIN).
- **`documentos/DocumentacaoService.situacao()`** é a regra documental: a Fase 2 usa `podeCandidatar`; a Fase 4 usa `documentosValidados` para o início do estágio.
- **`candidaturas/Candidatura.mudarPara()`** é o único sítio onde o estado de uma candidatura muda: valida a transição e grava o histórico.
- **`candidaturas/EncerramentoCandidaturas`** concentra as mudanças automáticas (retiradas, vaga preenchida/encerrada, expiração). `VagaService.encerrarVaga` usa-o, daí a seta `vagas --> candidaturas`.
- **`estagios/`** (Fase 4): `CriacaoEstagio` é chamada por `CandidaturaService.confirmar`; a regra "estágio não interrompido" (`EstagioRepository.existsByEstudante_IdAndEstadoNot`) é usada pelas candidaturas e pelas recomendações (daí `candidaturas & ia --> estagios`). `AcessoEstagio` decide quem vê o quê (404 fora do alcance); `Pendencias` e `ResumoEstagio` são classes puras; `TransicoesEstagioJob` inicia e conclui os estágios.
- **`avaliacao/`** (Fase 5B): `AcessoAvaliacao` reutiliza o `AcessoEstagio`. `Prazos`, `SugestaoFicha` e `NotaFinal` são classes puras. A ficha usa o `ResumoService.calcular` da Fase 4/5A para as sugestões e a prova. `TransicoesEstagio` cria a avaliação no início do estágio (daí `estagios --> avaliacao`).
- **`notificacao/`** (Fase 6): os módulos publicam eventos curtos (pacotes `*/eventos`, por exemplo `CandidaturaMudou`, `EstagioRegistado`, `AvaliacaoRegistada`) e **não dependem** de `notificacao`. Os ouvintes (`notificacao/ouvintes/Avisos*`) correm depois do commit, leem os dados e chamam o `NotificacaoService`. `HistoricoEstagios.registar` e `HistoricoAvaliacoes.registar` publicam um evento por linha de histórico. Só os controllers que devolvem senhas ou convites usam `EntregaCredenciais` (seta tracejada). As ligações SSE (`CanalTempoReal`) ficam em memória: funciona com **uma** instância do backend.
- **`seguranca/`**: usado pelo `identity/` (login, troca e reposição de senha) e pelo `SecurityConfig` (filtro do limite por IP). Não depende de outros módulos de negócio.
- **`ia/`** (Fase 3): `vetores/MarcadorVetores` é chamado pelos serviços de estudantes, vagas e cursos para marcar vetores pendentes (daí as setas para `ia`); `vetores/ProcessadorVetores` trata-os em segundo plano (`vetores/CalculoImediato` arranca logo para o perfil de um estudante; `notificacao/ouvintes/SinalCompatibilidade` avisa a página dele); `compatibilidade/CalculadoraCompatibilidade` compõe a pontuação sem aceder à base; `recomendacoes/RecomendacaoService` serve as rotas. As candidaturas usam `ServicoCompatibilidade` ao candidatar-se.

## 3.4 Segurança em detalhe

### Rotas públicas (sem token)

| Verbo | Rota |
|---|---|
| POST | `/api/auth/login` |
| POST | `/api/empresas` (registo de empresa) |
| POST | `/api/empresas/ativar-conta` |
| GET | `/actuator/health` |

### Rota que só exige token (aceita senha por trocar)

| Verbo | Rota |
|---|---|
| POST | `/api/auth/alterar-senha` |

### Proteção do login e da troca de senha

- **Limite por IP:** o `FiltroLimitePedidos` corre antes da validação do token e conta os `POST` a `/api/auth/login` e `/api/auth/alterar-senha` por IP (20/min cada, em memória). Acima disso responde **429** com `Retry-After`.
- **Bloqueio por falhas:** `ProtecaoLogin` guarda as falhas por identificador escrito na tabela `tentativa_login` (5 falhas → 15 min). Um identificador bloqueado dá 429 com a hora do fim (`AcessoSuspenso`, tratado no `ErroApiHandler`), sem verificar a senha; a falha que bloqueia também.
- **Registo:** `RegistoAcessosService` grava cada tentativa em `registo_acesso` (com IP e navegador), numa transação própria. O ADMIN consulta em `GET /api/seguranca/acessos`; a `LimpezaAcessosJob` apaga o que tem mais de 180 dias e as linhas de `tentativa_login` que já não têm efeito.
- **Sem transação durante o BCrypt:** `autenticar` e `alterarSenha` leem a conta numa transação curta e gravam com instruções próprias. Com uma transação aberta, cada login seguraria uma ligação e pediria outra para gravar a falha, e uns 10 logins simultâneos esgotariam o pool (10 ligações).
- O filtro compara o caminho **já descodificado** (`/api/auth/%6Cogin` conta como `/api/auth/login`).

### Todas as outras rotas exigem, por esta ordem

1. Token JWT válido (assinatura, emissor `gestao-estagios-insutec`, não expirado), senão **401**. Exceção: pedidos para rotas sem controller passam sem token e dão **404** (`RotaInexistente` no `SecurityConfig`).
2. `alteracaoSenhaObrigatoria = false` no token, senão **403**.
3. Conta **ativa** e **não bloqueada** na base de dados (confirmado em cada pedido), senão **403**.
4. Papel exigido pela rota (`@PreAuthorize`), senão **403** com mensagem.
5. Regras de pertença no serviço (ex.: a vaga é desta empresa?), que dão **403** ou **404** com mensagem.

> Os passos 1 a 3 são feitos pelo filtro de segurança e respondem **sem corpo** (só o código e o cabeçalho
> `WWW-Authenticate`). Os passos 4 e 5 respondem com `{"mensagem": "..."}`.

### Conteúdo do token (JWT)

| Campo | Exemplo | Significado |
|---|---|---|
| `iss` | `gestao-estagios-insutec` | Quem emitiu |
| `sub` | `"7"` | ID do utilizador |
| `iat` / `exp` | datas | Emitido em / expira em (1 h depois) |
| `papeis` | `["ESTUDANTE"]` | Papéis (o Spring converte-os em `ROLE_ESTUDANTE`) |
| `alteracaoSenhaObrigatoria` | `true` | Se ainda tem de trocar a senha |

### CORS

Só a origem definida em `FRONTEND_URL` (por omissão `http://localhost:4200`) pode chamar a API a partir de um browser.
Métodos permitidos: GET, POST, PUT, PATCH, DELETE, OPTIONS. Ferramentas como Postman e curl não são afetadas pelo CORS.

## 3.5 Tratamento de erros

Todas as exceções passam pelo `shared/exception/ErroApiHandler`, que as transforma numa resposta `{"mensagem": "..."}`:

| Exceção (no código) | Código HTTP | Quando |
|---|---|---|
| `MethodArgumentNotValidException` | 400 | Um campo falha a validação (`@NotBlank`, `@Size`…). Devolve a mensagem do **primeiro** campo inválido. |
| `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException`, `MissingServletRequestParameterException`, `MissingServletRequestPartException` | 400 | JSON mal formado, valor de enum inválido, parâmetro ou ficheiro em falta. Mensagem: "O pedido contém dados em falta ou num formato inválido." |
| `CredenciasIncorretas` / `ResponseStatusException` | o indicado (401 no login) | Credenciais inválidas |
| `AcessoNegadoException` | 403 | Autenticado mas sem acesso a este recurso |
| `AccessDeniedException` (do `@PreAuthorize`) | 403 | Papel sem permissão. Mensagem: "Não tem permissão para executar esta operação." |
| `RecursoNaoEncontradoException`, `EntidadadeNaoEcontrada` | 404 | Não existe (ou não é seu) |
| `RecursoDuplicadoException` | 409 | Já existe (email, NIF, nome de curso…) |
| `ObjectOptimisticLockingFailureException` | 409 | Dois pedidos alteraram o mesmo registo ao mesmo tempo |
| `DataIntegrityViolationException` | 409 | A base de dados recusou (restrição única, etc.) |
| `MaxUploadSizeExceededException` | 413 | Ficheiro acima de 5 MB |
| `RegraNegocioException` | 422 | Os dados têm o formato certo, mas violam uma regra (ex.: documento já validado) |

## 3.6 Modelo de dados

Gerido pelas migrations em `src/main/resources/db/migration/`:

| Migration | O que cria |
|---|---|
| `V1__extensoes` | Extensão `vector` (pgvector), para os vetores da IA |
| `V2__instituicao_e_cursos` | `instituicao` (com o INSUTEC registado) e `curso` |
| `V3__contas_e_papeis` | `usuario` (troca de senha obrigatória, instituição), `papel` (ADMIN, ESTUDANTE, INSTITUICAO, EMPRESA, SUPERVISOR, ORIENTADOR), `usuario_papel`, `tentativa_login` (falhas e bloqueio por identificador escrito), `registo_acesso` (evento, conta, identificador, IP, navegador, data) |
| `V4__empresas` | `empresa` (NIF único, estado de aprovação, tipo e localidade para a ficha oficial), `convite_empresa` (token único, um por empresa), `supervisor` |
| `V5__estudantes_e_orientadores` | `ficheiro` (metadados; o conteúdo fica no disco), `estudante` (perfil, CV e texto do CV para a IA), `estudante_idioma`, `competencia`, `estudante_competencia`, `orientador` |
| `V6__documentos` | `tipo_documento` (obrigatório, visível para a empresa, `origem` "Emitido pelo INSUTEC", `exige_validacao`) e `documento_estudante` (estado, validação `MANUAL`/`AUTOMATICA`/`DISPENSADA`, campos da verificação automática, `versao`) |
| `V7__vagas` | `vaga`, `vaga_competencia` (obrigatória/desejável, nível mínimo), `vaga_curso_alvo` |
| `V8__candidaturas` | `candidatura` (uma por vaga e estudante; no máximo uma CONFIRMADA por estudante, por índice único parcial — retirado na V28), `entrevista`, `historico_candidatura` |
| `V9__vetores_ia` | `vetor_ia` (um `vector(384)` por estudante, vaga, área da vaga e curso; índice HNSW para as vagas) |
| `V10__estagios_e_presenca` | `estagio` (horário, modalidade, local e raio, interrupção), `estagio_historico`, `pedido_interrupcao` (um aberto por estágio), `registo_diario` (um por dia, com entrada/saída, localização, avisos e falta), `tarefa`, `tarefa_historico`, `registo_tarefa` (apagadas na V19), `dia_especial`, `observacao` |
| `V11__avaliacao` | `avaliacao` (uma por estágio), `ficha_empresa` (8 critérios 1–5), `relatorio_estagio`, `classificacao_criterio` (a–h, 0–20), `avaliacao_historico` |
| `V12__ano_letivo` | `ano_letivo` (um ativo por instituição) e `etapa_ano_letivo` (cinco etapas com datas) |
| `V13__documentos_apoio_e_estagio_externo` | `documento_apoio` (destinatários), `pedido_estagio_externo` (um pendente por estudante); `estagio.externo`, `horario_confirmado_em`, `acompanhamento`, sem vaga nem candidatura no externo; `empresa` aceita `EXTERNA`; `ficha_empresa.ficheiro_id` |
| `V14__estagio_normal_com_vaga` | `ck_estagio_origem`: um estágio normal tem candidatura **e** vaga; só o externo dispensa as duas |
| `V15__notificacoes` | `notificacao` (destinatário, tipo, título, mensagem, link, `referencia` para não repetir lembretes, `lida_em`; fila do email: `email_estado` NAO_APLICAVEL/PENDENTE/ENVIADO/FALHOU, `email_tentativas`, `email_proxima_tentativa`) |
| `V16__redefinicao_senha` | `redefinicao_senha` (link de redefinição da senha de um ADMIN: `token_hash` SHA-256 único, `criado_por_id`, `expira_em` 24 h, `usado_em`, `anulado_em`) |
| `V17__vaga_alteracao` | `vaga_alteracao` (histórico das alterações de uma vaga publicada) |
| `V18__tipo_documento_aplica_a` | `tipo_documento.aplica_a` (TODOS, ATE_INICIO, SEM_ESTAGIO) |
| `V19__plano_atividades` | Apaga `tarefa`, `tarefa_historico` e `registo_tarefa`; cria `plano_modelo` + `plano_modelo_atividade` (modelos da empresa, prazo em "dia N"), `atividade` (plano de cada estágio: prazo, estado, lembrete), `atividade_submissao` (entregas fechadas, com a decisão), `atividade_anexo` (até 3 ficheiros por entrega) e `atividade_historico` |
| `V21__plano_ajustado` | Plano Base: `plano_modelo` + enquadramento e objetivo geral, `plano_modelo_objetivo`, `plano_modelo_curso`, `plano_modelo_competencia`, `plano_modelo_fase`, campos novos em `plano_modelo_atividade` (+ competências); `vaga.plano_modelo_id`; plano do estágio: `plano_estagio` (+ objetivos, competências, `formalizado_em`), `plano_estagio_historico`, `atividade_fase`, campos novos em `atividade` (+ `iniciada_em`, `concluida_em`, competências), `atividade_tarefa`; estados `EM_EXECUCAO` e `EM_CORRECAO`; decisão `CORRECAO` |
| `V22__plano_modelo_sem_descricao` | Retira `plano_modelo.descricao` (repetia o objetivo geral; 2026-11-20) |
| `V23__avisos_plano_antes_do_inicio` | Apaga os avisos `PLANO_ALTERADO` de estágios que ainda não começaram (enviados antes da regra de 2026-11-20) |
| `V25__estagio_externo_concluido` | Pedido externo `concluido` com `horas_totais` e `relatorio_ficheiro_id` (horário opcional, com `CHECK`); `estagio.sem_acompanhamento` e `horas_declaradas`; devolução do relatório (`relatorio_estagio.devolvido_em`, `motivo_devolucao`) |
| `V24__edicao_dados` | `usuario.telefone` (o telefone do supervisor passa para a conta); BI, emergência, turma e turno do estudante; departamento e formação do supervisor; área do orientador; representante e website da empresa; tabela `alteracao_email` (pedidos de mudança de email, só o hash do token) |
| `V27__historico_mes` | `historico_mes`: totais de cada mês fechado para o histórico do ADMIN (contas por papel, empresas, acessos, falhas de login, bloqueios, emails); acessos/emails `NULL` quando o mês já estava fora da retenção; gravado uma vez (Fase 7 B) |
| `V29__vaga_encerrada_em` | `vaga.encerrada_em` (preenchida ao passar a `ENCERRADA`; as já encerradas recebem `atualizado_em`), para o relatório da empresa (2026-12-04) |
| `V30__relatorio_semanal` | `empresa.relatorio_semanal` (ligado por omissão); índice único parcial `uk_notificacao_relatorio_semanal` (um envio por empresa e semana); `ck_falha_tipo` com `RELATORIO_SEMANAL` (2026-12-04) |
| `V31__cartas_estagio` | Papel `COORDENADOR_CURSO`; `coordenador_curso` (+ `coordenador_curso_curso`), `carta_configuracao` (texto, carimbo, logótipo), `pedido_carta` (estados, cópias da emissão, número e código únicos, PDF) e `carta_numeracao` (2026-12-06) |
| `V32__atividade_sem_objetivo_responsavel` | Apaga `objetivo` de `plano_modelo_atividade` e `atividade`, e `responsavel` de `plano_modelo_atividade` (o da `atividade` fica) (2026-12-09) |
| `V33__compatibilidade` | Compatibilidade em três fases: `vaga.so_cursos_indicados`, `ano_minimo` (1–5) e `modalidade_exigida`; `area_interesse` (10 áreas iniciais) e `estudante_area_interesse`; `candidatura.elegivel` (null = por recalcular); `ck_vetor_ia_tipo` com `INTERESSES` (2026-12-10) |
| `V35__cv_verificado` | `estudante.cv_parece_cv` (o PDF enviado parece um CV; null = por verificar); os CVs já enviados voltam a ser lidos e verificados (`cv_texto_ficheiro_id` a null e vetor do estudante PENDENTE) (2026-12-12) |
| `V36__recalcular_fechadas` | Põe `candidatura.elegivel` a null nas candidaturas fechadas, para o `RecalculoInicial` as recalcular (passam a acompanhar os dados atuais) (2026-12-12) |
| `V37__metas_painel` | `ano_letivo.meta_colocacao` (1–100) e `meta_colocacao_data`; `instituicao.limite_estagiarios_orientador` (1–99), para o painel E4 (2026-12-21) |
| `V38__prazos_comuns` | `etapa_ano_letivo` só com REGISTO_DOCUMENTACAO e CANDIDATURAS (apaga as outras 3); `ano_letivo.notas_fechadas_ate` (dentro do ano), para o percurso dos estudantes (2026-12-21) |
| `V39__logotipo_instituicao` | `instituicao.logotipo_ficheiro_id` (o logótipo de todo o sistema); o que estava em `carta_configuracao.logotipo_ficheiro_id` passa para lá e essa coluna sai (2026-12-29) |
| `V40__morada_instituicao` | `instituicao.morada` (até 200), ao lado do email e do telefone; os três aparecem nos rodapés dos PDF (2026-12-29) |
| `V34__recalcular_compatibilidade` | Põe `candidatura.elegivel` a null nas candidaturas ativas, para o `RecalculoInicial` as recalcular com a regra nova (o que falta conta 0) (2026-12-10) |
| `V28__um_estagio_ativo_por_estudante` | Retira o índice `uk_candidatura_confirmada_estudante` e cria `uk_estagio_ativo_estudante` (um estágio não interrompido por estudante, também nos externos e internos): depois de uma interrupção o estudante pode confirmar outra oferta (2026-11-25) |
| `V20__falhas_sistema` | `falha_sistema` (falhas das tarefas em segundo plano para o ADMIN; índice único parcial `(tipo, chave)` das em aberto) |

> **2026-11-01:** as migrações foram reescritas de raiz, em português e organizadas por módulo (antes eram V1–V20, as primeiras em inglês). O esquema final é o mesmo, exceto `papeis` → `papel`, `convites_empresas` → `convite_empresa` e `registo_acesso.user_agent` → `navegador`. As bases existentes têm de ser recriadas; a próxima migração livre era a **V13** (depois usada pelos documentos de apoio e o estágio externo).

```mermaid
erDiagram
    INSTITUICAO ||--o{ USUARIO : "tem (coordenação, orientadores, estudantes)"
    INSTITUICAO ||--o{ CURSO : oferece
    INSTITUICAO ||--o{ TIPO_DOCUMENTO : define
    USUARIO }o--o{ PAPEIS : "usuario_papel"
    USUARIO ||--o| ESTUDANTE : "é (mesmo id)"
    USUARIO ||--o| ORIENTADOR : "é (mesmo id)"
    USUARIO ||--o| SUPERVISOR : "é (mesmo id)"
    USUARIO ||--o| EMPRESA : "é responsável de"
    CURSO ||--o{ ESTUDANTE : frequenta
    ESTUDANTE ||--o{ ESTUDANTE_IDIOMA : fala
    ESTUDANTE ||--o{ ESTUDANTE_COMPETENCIA : tem
    COMPETENCIA ||--o{ ESTUDANTE_COMPETENCIA : "usada em"
    ESTUDANTE ||--o| FICHEIRO : "CV"
    ESTUDANTE ||--o{ DOCUMENTO_ESTUDANTE : envia
    TIPO_DOCUMENTO ||--o{ DOCUMENTO_ESTUDANTE : classifica
    FICHEIRO ||--|| DOCUMENTO_ESTUDANTE : "conteúdo"
    EMPRESA ||--o{ SUPERVISOR : emprega
    EMPRESA ||--o{ VAGA : publica
    EMPRESA ||--o| CONVITES_EMPRESAS : "convite pendente"
    VAGA ||--o{ CANDIDATURA : recebe
    ESTUDANTE ||--o{ CANDIDATURA : faz
    CANDIDATURA ||--o| ENTREVISTA : marca
    CANDIDATURA ||--o{ HISTORICO_CANDIDATURA : regista
```

### Notas sobre o modelo

- **Herança por chave partilhada:** `estudante`, `orientador` e `supervisor` usam como chave o mesmo `id` do `usuario`. O ID de um estudante na API é, portanto, o ID da sua conta.
- **Estados guardados como texto** com `CHECK` na base: `empresa.estado_aprovacao` (PENDENTE, APROVADA, REJEITADA), `vaga.estado` (RASCUNHO, PUBLICADA, ENCERRADA, CANCELADA), `documento_estudante.estado` (PENDENTE, VALIDADO, REJEITADO), `candidatura.estado` (11 estados, ver [candidaturas](api/candidaturas.md#estados)).
- **Um documento por tipo e por estudante** (`UNIQUE (estudante_id, tipo_documento_id)`).
- **Campos já criados para o futuro:** `documento_estudante.verificacao_auto_*` e `tipo_documento.permite_validacao_automatica` (verificação por IA), extensão `vector` (Fase 3).
- **Datas** em `timestamptz` (com fuso). Na API saem em formato ISO-8601 UTC, ex.: `2026-10-27T14:03:11.512Z`.
