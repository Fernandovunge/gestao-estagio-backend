# 4. Fluxos de processamento

Este documento explica **o que acontece por dentro** em cada situação: primeiro o caminho genérico de qualquer
pedido, depois os fluxos de negócio principais.

## 4.1 Caminho de um pedido (qualquer rota)

Exemplo: o estudante pede `PUT /api/estudantes/me/perfil`.

```mermaid
sequenceDiagram
    autonumber
    participant C as Cliente (frontend/Postman)
    participant S as Filtro de segurança
    participant DB as PostgreSQL
    participant Ctl as Controller
    participant Svc as Service
    participant H as ErroApiHandler

    C->>S: PUT /api/estudantes/me/perfil<br/>Authorization: Bearer <token>
    S->>S: Valida assinatura, emissor e validade do token
    alt token inválido ou ausente
        S-->>C: 401 (sem corpo)
    end
    S->>S: alteracaoSenhaObrigatoria = true?
    alt sim
        S-->>C: 403 (sem corpo)
    end
    S->>DB: A conta (sub) está ativa e não bloqueada?
    alt não
        S-->>C: 403 (sem corpo)
    end
    S->>Ctl: Pedido autorizado
    Ctl->>Ctl: @PreAuthorize("hasRole('ESTUDANTE')")
    Ctl->>Ctl: @Valid valida o JSON (tamanhos, obrigatórios)
    Ctl->>Svc: atualizarMeu(autenticação, dados)
    Svc->>DB: abre transação · lê o estudante pelo ID do token
    Svc->>Svc: aplica regras (links https, idiomas não repetidos…)
    Svc->>DB: grava · commit
    Svc-->>Ctl: PerfilEstudanteResponse (DTO)
    Ctl-->>C: 200 + JSON
    Note over Ctl,H: Se algo falhar (validação, regra, não encontrado),<br/>a exceção vai para o ErroApiHandler
    H-->>C: 4xx + {"mensagem": "..."}
```

**Pontos-chave**

- A identidade vem **sempre do token**, nunca do corpo do pedido. Um estudante não consegue alterar o perfil de outro mudando um ID, porque as rotas `/me/...` usam o ID do token.
- Cada método de serviço que grava corre numa **transação**: ou grava tudo, ou não grava nada.
- Os DTOs de resposta são montados **dentro** da transação (`open-in-view: false`).

## 4.1.1 Login (com proteção contra tentativas)

```mermaid
flowchart TD
    A[POST /api/auth/login] --> B{Mais de 20 pedidos<br/>deste IP neste minuto?}
    B -- sim --> B1[429 + Retry-After<br/>regista LIMITE_IP uma vez]
    B -- não --> C{Identificador bloqueado?<br/>5 falhas há menos de 15 min}
    C -- sim --> C1[429 com a hora do fim · regista LOGIN_BLOQUEADO]
    C -- não --> D{Conta existe?<br/>nº de estudante, depois email}
    D -- não --> D1[verifica a senha contra hash falso] --> F
    D -- sim --> E{Senha certa?}
    E -- não --> F[conta 1 falha · regista o motivo<br/>5.ª falha: regista BLOQUEIO_ATIVADO] --> F1[401<br/>429 com a hora se bloqueou]
    E -- sim --> G{Conta ativa?}
    G -- não --> G1[401 · regista LOGIN_CONTA_INDISPONIVEL<br/>não conta como falha]
    G -- sim --> H[apaga as falhas do identificador]
    H --> I{ADMIN/coordenação<br/>com senha < 12?}
    I -- sim --> I1[marca troca obrigatória]
    I -- não --> J
    I1 --> J[regista LOGIN_SUCESSO · 200 + token]
```

- A mensagem do 401 é sempre a mesma (`Credencias inválidas ou conta indisponivel`).
- Repor a senha (ADMIN ou coordenação) apaga as falhas do email e do nº de estudante da conta, e regista `SENHA_REPOSTA` com quem a repôs.

## 4.2 Ciclo de vida de uma conta criada por outra pessoa

Aplica-se a coordenação (INSTITUICAO), orientadores, estudantes e supervisores.

```mermaid
stateDiagram-v2
    [*] --> SenhaTemporaria: criada (POST) → senha por email (ou na resposta, se o email falhar)
    SenhaTemporaria --> Ativa: POST /auth/alterar-senha
    Ativa --> SenhaTemporaria: repor-senha (nova senha temporária)
    Ativa --> Desativada: desativar
    SenhaTemporaria --> Desativada: desativar
    Desativada --> Ativa: ativar (mantém a senha)
```

1. Quem tem permissão cria a conta. O sistema gera a senha temporária, guarda só o **hash** BCrypt e marca `alteracaoSenhaObrigatoria = true`.
2. Depois de gravar a conta, o sistema envia a senha temporária **por email** ao dono (Fase 6) e a resposta traz `credenciaisEnviadas: true` sem a senha. Se o email estiver desligado ou falhar, a senha aparece **uma vez** na resposta (`credenciaisEnviadas: false`) e quem criou entrega-a ao dono.
3. O dono faz login → recebe um token com `alteracaoSenhaObrigatoria: true` → só consegue chamar `alterar-senha`.
4. Depois de trocar, recebe um **token novo**, sem a marca, e passa a usar o sistema normalmente.

## 4.3 Empresa: do registo ao primeiro login

Desde 2026-12-04 a empresa escolhe a senha no registo; nunca é obrigada a trocá-la.

```mermaid
sequenceDiagram
    autonumber
    actor E as Empresa
    actor A as ADMIN
    participant API as Backend

    E->>API: POST /api/empresas {…, senha} (público)
    API->>API: Normaliza e valida o NIF (10 dígitos ou BI)<br/>email e NIF únicos · senha forte
    API->>API: Cria utilizador EMPRESA inativo com a senha escolhida
    API-->>E: 201 · estado PENDENTE · contaAtiva false
    E->>API: POST /api/auth/login (antes da aprovação)
    API-->>E: 401
    A->>API: GET /api/empresas/estado/PENDENTE
    A->>API: POST /api/empresas/{id}/aprovar
    API->>API: estado APROVADA · ativa a conta (sem convite)
    API-->>E: Email "Registo aprovado" com o botão Entrar
    API-->>A: 200 · contaAtiva true · credenciaisEnviadas (o aviso seguiu?)
    E->>API: POST /api/auth/login {emailContacto, senha}
    API-->>E: 200 · token (sem troca obrigatória)
```

**Desvios possíveis**

- **Registo anterior a 2026-12-04 (sem senha)** → a aprovação cria a conta inativa com uma senha aleatória e gera o convite
  de 48 h, como antes: `POST /api/empresas/ativar-conta {token, definirSenha}` → 204; se o link expirou ou se perdeu, o ADMIN
  chama `POST /api/empresas/{id}/reenviar-convite`. Estas contas ficam com `alteracaoSenhaObrigatoria = true` até a senha
  ser definida pelo convite.
- **O ADMIN tenta ativar em Contas a conta de uma empresa por aprovar ou desativada** → 422 (a aprovação não se salta).
- **Empresa rejeitada** → `PATCH /api/empresas/{id}/rejeitar` (só se ainda não foi aprovada); a conta continua inativa.
- **Empresa desativada** → a conta do responsável também fica inativa e os convites pendentes são apagados.
  Reativar a empresa reativa também a conta do responsável, se ele já tinha senha (volta a entrar com a mesma). Num registo
  antigo que ainda não tinha ativado a conta, ela continua inativa e o ADMIN reenvia o convite.

## 4.4 Estudante: da criação ao perfil completo

```mermaid
flowchart TD
    A[Coordenação cria o estudante<br/>POST /api/estudantes] --> B[Estudante faz login com nº de estudante<br/>ou email + senha temporária]
    B --> C[Troca a senha<br/>POST /api/auth/alterar-senha]
    C --> D[Preenche o perfil<br/>PUT /api/estudantes/me/perfil]
    D --> E[Competências<br/>PUT /api/estudantes/me/competencias]
    E --> F[CV em PDF<br/>POST /api/estudantes/me/cv]
    F --> G[Documentos obrigatórios<br/>POST /api/estudantes/me/documentos/tipoId]
    G --> H{GET /api/estudantes/me/perfil<br/>completude = 100%?}
    H -- não --> I[Ver completude.emFalta e completar]
    I --> D
    H -- sim --> J[Perfil pronto para candidaturas - Fase 2]
```

### Como se calcula a completude

São 9 itens com o mesmo peso. `percentagem = arredondar(cumpridos ÷ 9 × 100)`.

| # | Item (texto em `emFalta`) | Cumprido quando |
|---|---|---|
| 1 | Curso | A coordenação associou um curso |
| 2 | Ano curricular | A coordenação indicou o ano |
| 3 | Resumo | Texto não vazio |
| 4 | Localização | Texto não vazio |
| 5 | Disponibilidade | PRESENCIAL, REMOTO ou HIBRIDO |
| 6 | Pelo menos 3 competências | 3 ou mais |
| 7 | Pelo menos 1 idioma | 1 ou mais |
| 8 | CV | CV enviado |
| 9 | Documentos obrigatórios | Todos os tipos **obrigatórios e ativos que se aplicam à fase do estudante** (`aplicaA`) foram entregues (em qualquer estado). Se não existir nenhum, conta como cumprido. |

Exemplos: 9/9 = 100 %, 8/9 = 89 %, 7/9 = 78 %, 0/9 = 0 %.

## 4.5 Documentos: envio, validação e rejeição

### Estados de um documento

```mermaid
stateDiagram-v2
    [*] --> PENDENTE: estudante envia
    PENDENTE --> PENDENTE: estudante substitui
    PENDENTE --> VALIDADO: coordenação valida (lote)
    PENDENTE --> REJEITADO: coordenação rejeita (com motivo)
    REJEITADO --> PENDENTE: estudante reenvia
    VALIDADO --> REJEITADO: coordenação reabre (rejeita)
    PENDENTE --> [*]: estudante apaga
    REJEITADO --> [*]: estudante apaga
```

- **VALIDADO** é o único estado que o estudante não pode alterar nem apagar.
- Reenviar limpa o motivo de rejeição, quem validou e quando, e volta a `PENDENTE`.

### Fluxo da coordenação (com proteção contra substituições)

```mermaid
sequenceDiagram
    autonumber
    actor Co as Coordenação
    actor Es as Estudante
    participant API as Backend

    Co->>API: GET /api/documentos/pendentes
    API-->>Co: lista com id e ficheiroId (ex.: id 5, ficheiroId 12)
    Co->>API: GET /api/documentos/5/ficheiro (abre o PDF)
    Es->>API: POST /api/estudantes/me/documentos/1 (substitui → ficheiroId 13)
    Co->>API: POST /api/documentos/validar {documentos:[{id:5, ficheiroId:12}]}
    API->>API: ficheiro atual (13) ≠ ficheiro visto (12)
    API-->>Co: 200 · validados 0 · ignorados [{id 5, "O documento foi substituído entretanto. Abra-o novamente."}]
```

### Situação documental (regra usada nas próximas fases)

Calculada por `DocumentacaoService.situacao()` e mostrada no perfil do estudante (`documentacao`).
Só contam os tipos **ativos** e, dos obrigatórios, só os que **se aplicam à fase do estudante** (`aplicaA`: todos / até ao início do
estágio / só sem estágio — ver [api/documentos.md](api/documentos.md#a-quem-se-aplica-um-tipo-obrigatório-aplicaa)). A fase vem dos
estágios (em preparação > em curso > concluído; interrompido não conta). Um tipo que não se aplica e que o estudante já entregou
continua na sua lista, mas como não obrigatório.

| Situação dos tipos obrigatórios | `podeCandidatar` | `documentosValidados` |
|---|---|---|
| Algum em falta | ❌ false | ❌ false |
| Algum rejeitado | ❌ false | ❌ false |
| Todos entregues, algum pendente | ✅ true | ❌ false |
| Todos validados | ✅ true | ✅ true |

- **Candidaturas** exigem `podeCandidatar = true`.
- **O início do estágio** exige `documentosValidados = true` (só com os tipos que se aplicam a quem está em preparação).

## 4.5.1 Declarações do INSUTEC e tipos sem validação (Fase 3)

1. A coordenação marca o tipo como **emitido pelo INSUTEC** (`origem = INSTITUICAO`) ou do estudante, e diz se exige validação (o do INSUTEC nunca exige).
2. O estudante envia o PDF como os outros. Num tipo sem validação fica logo `VALIDADO` (`origemValidacao = DISPENSADA`): conta para a candidatura e para o início do estágio, e não entra na fila.
3. Enquanto não tiver estágio, o estudante pode substituir ou apagar estes documentos.
4. Quando se candidata, a empresa vê os documentos visíveis; os do INSUTEC aparecem com o rótulo "Emitido pelo INSUTEC".

## 4.6 Vaga: ciclo de vida

```mermaid
stateDiagram-v2
    [*] --> RASCUNHO: POST /api/vagas (empresa aprovada e ativa)
    RASCUNHO --> PUBLICADA: PATCH /publicar (data-limite não passou)
    PUBLICADA --> ENCERRADA: PATCH /encerrar
```

- Só a empresa dona gere a vaga (outra empresa recebe 403).
- Os estudantes, a coordenação e o ADMIN só veem vagas **PUBLICADAS** de empresas **aprovadas e ativas**.
- O estado `CANCELADA` existe na base mas ainda não tem rota.
- Encerrar a vaga encerra também as candidaturas ativas. A vaga é encerrada automaticamente quando todos os lugares ficam confirmados.

## 4.6.1 Candidatura: da candidatura à confirmação (Fase 2)

```mermaid
sequenceDiagram
    actor E as Estudante
    participant API
    actor R as Empresa
    E->>API: POST /vagas/{id}/candidaturas
    API->>API: vaga aberta (prazo, lugar livre)? já confirmou? duplicada? limite 5? podeCandidatar?
    API-->>E: 201 SUBMETIDA
    R->>API: PUT /candidaturas/{id}/entrevista
    API-->>R: EM_ENTREVISTA (data, formato, local/link)
    R->>API: POST /candidaturas/{id}/aprovar {prazoResposta}
    API->>API: há lugar? (confirmadas + ofertas < lugares)
    API-->>R: APROVADA (prazo até ao fim do dia indicado)
    E->>API: POST /candidaturas/{id}/confirmar
    API->>API: bloqueia a vaga; prazo ok? vaga com lugar?
    API->>API: outras candidaturas do estudante → RETIRADA
    API->>API: vaga cheia? → vaga ENCERRADA + restantes → ENCERRADA
    API-->>E: CONFIRMADA
```

- A **vaga fica bloqueada** durante a confirmação, para que duas confirmações simultâneas não ultrapassem os lugares.
- Se o prazo já passou, a confirmação responde 422 e a candidatura fica `EXPIRADA`, gravada numa transação própria para não ser desfeita com o erro. A tarefa de hora a hora faz o mesmo às ofertas que ninguém tentou confirmar.
- A **fila de documentos** da coordenação mostra primeiro os estudantes com candidatura `APROVADA` ou `CONFIRMADA`.

## 4.6.2 Compatibilidade e recomendações (Fase 3)

Os vetores são calculados **em segundo plano**; os pedidos dos utilizadores só leem da base.

```mermaid
sequenceDiagram
    participant E as Estudante / Empresa
    participant API as Spring
    participant DB as PostgreSQL (pgvector)
    participant JOB as Tarefa (a cada 10 s)
    participant PY as Serviço Python

    E->>API: grava perfil / CV / vaga / competências
    API->>DB: dados + vetor_ia = PENDENTE (mesma transação)
    Note over API,JOB: perfil do estudante: depois de gravar, o cálculo arranca logo (CalculoImediato), sem esperar 10 s
    JOB->>DB: reserva até 20 PENDENTE, perfis de estudante primeiro (FOR UPDATE SKIP LOCKED)
    JOB->>PY: POST /v1/cv/texto (só se o CV mudou) → texto + pareceCv (não parece CV → o texto não conta)
    JOB->>JOB: compõe os textos; hash igual ao anterior? → não chama o Python
    JOB->>PY: POST /v1/vetores (um pedido para o lote)
    JOB->>DB: grava vetores (ATUALIZADO) e recalcula candidatura.compatibilidade de todas as candidaturas
    JOB-->>E: evento SSE "compatibilidade" (só ao estudante cujo perfil foi calculado)
    E->>API: GET /vagas/recomendadas
    API->>DB: 100 vagas abertas mais próximas (ordem pelo vetor)
    API->>API: elegibilidade, P, S e Score; tira as não elegíveis, ordena e pagina
```

**Compatibilidade em três fases (2026-12-10):** 1) elegibilidade pelos requisitos obrigatórios da vaga (não
elegível → vê a vaga, mas candidatar dá 422 e não aparece nas recomendações); 2) P = Σ wᵢ × Cᵢ com os critérios
CC01–CC05; 3) S pelo cosseno dos vetores; Score = 0,6 × P + 0,4 × S. Mudar os requisitos (ou os cursos-alvo) de uma
vaga recalcula logo a elegibilidade das candidaturas; mudar as áreas de interesse do estudante marca o vetor
`INTERESSES`, que, ao ficar pronto, recalcula as candidaturas dele. Desde 2026-12-12 o recálculo abrange **todas** as
candidaturas, também as fechadas: a lista da empresa (valor gravado) bate sempre com o painel (calculado na hora).
No arranque, as candidaturas com `elegivel` por preencher são calculadas uma vez. Regras em [api/ia.md](api/ia.md#as-três-fases).

**Perfil alterado (2026-12-16):** o estudante não espera pela volta de 10 s nem pelas vagas na fila. Depois de gravar,
o vetor dele é calculado logo (fora do pedido) e vai à frente na fila; até lá, o vetor anterior continua a servir
(as recomendações não desaparecem e `aAtualizar` vem `true`). Quando o novo fica pronto, o evento `compatibilidade`
faz a página das vagas voltar a pedir as recomendações, sem recarregar.

- **Python desligado:** o lote é desfeito e fica tudo `PENDENTE`, sem contar tentativas; o aviso no registo
  aparece no máximo de 5 em 5 minutos. As rotas respondem `A_CALCULAR` para o que ainda não tem vetor.
- **Erro causado pelos dados** (resposta 4xx do Python): a tentativa conta; espera 20 s, 40 s, 80 s…
  (máximo 10 min); à 5.ª falha o vetor fica `ERRO`.
- **CV ilegível** (digitalizado ou danificado): o perfil é calculado sem o CV.
- **Modelo diferente** do configurado: nada é gravado (os vetores de modelos diferentes não se comparam).

## 4.6.3 Estágio: do nascimento à conclusão (Fase 4)

```mermaid
stateDiagram-v2
    [*] --> EM_PREPARACAO: estudante confirma a oferta
    EM_PREPARACAO --> EM_CURSO: tarefa automática (ou logo a seguir à última atribuição) — data de início chegou (no próprio dia, a hora de entrada) e não há pendências
    EM_CURSO --> CONCLUIDO: tarefa automática — dia seguinte à data de fim
    EM_PREPARACAO --> INTERROMPIDO: coordenação (direto ou ao aceitar um pedido)
    EM_CURSO --> INTERROMPIDO: coordenação
    CONCLUIDO --> [*]
    INTERROMPIDO --> [*]
```

**Preparação:** a empresa indica supervisor, datas, horas semanais e dias de trabalho; a coordenação atribui o orientador; a coordenação valida os documentos obrigatórios. Enquanto faltar alguma coisa, o detalhe mostra as `pendencias`; se a data de início passar, o estágio aparece como **atrasado**.

**Dia a dia:**

```mermaid
sequenceDiagram
    autonumber
    actor Es as Estudante
    actor Su as Supervisor
    actor Or as Orientador
    participant API as Backend

    Es->>API: POST /estagios/{id}/registos (até 3 dias depois)
    Su->>API: POST /registos/{id}/devolver (comentário)
    Es->>API: PUT /registos/{id} (até 3 dias depois da devolução) → SUBMETIDO
    Su->>API: POST /estagios/{id}/registos/validar-lote
    Es->>API: POST /atividades/{id}/submeter (até ao prazo; fica fechada)
    Su->>API: POST /atividades/{id}/validar · /rejeitar (comentário)
    Su-->>API: (rejeitada ou não entregue) POST /atividades/{id}/novo-prazo
    Or->>API: POST /estagios/{id}/observacoes
```

- Um registo devolvido e não corrigido em 3 dias fica fixo e esse dia conta como falta.
- Um dia marcado como feriado ou falta justificada não se regista e não conta como esperado.
- O `GET /estagios/{id}/resumo` junta tudo em indicadores (assiduidade, pontualidade, horas, plano de atividades) como prova para a avaliação da Fase 5.
- O plano de atividades é da empresa (definido na preparação, com modelos) e é condição para o estágio começar; ver [api/atividades.md](api/atividades.md).

## 4.6.4 Presença: "Marcar presença" e "Marcar saída" (Fase 5A)

```mermaid
sequenceDiagram
    autonumber
    actor Es as Estudante (telemóvel)
    participant API as Backend
    actor Su as Supervisor

    Es->>API: POST /presenca/entrada {lat, lon, precisão}
    API->>API: hora do servidor · distância ao local (Haversine) · ATRASO?
    API-->>Es: 201 registo ABERTO (avisos, sem coordenadas)
    Es->>API: POST /presenca/saida {atividades, lat, lon}
    API->>API: horas = saída − entrada (− pausa se > 6 h), ½ h para baixo, máx. 12 · SAIDA_ANTECIPADA? FORA_DO_LOCAL?
    API-->>Es: 200 registo SUBMETIDO
    Su->>API: GET /estagios/{id}/registos
    API-->>Su: registos com avisos + coordenadas e distância
    alt esteve lá
        Su->>API: POST /registos/{id}/validar
    else não esteve
        Su->>API: POST /registos/{id}/falta {motivo} → FALTA (definitivo)
    end
```

**Casos especiais:**
- **Esqueceu "Marcar saída":** o registo fica `ABERTO`. O estudante completa-o com `PUT /registos/{id}/saida` (hora à mão, aviso `SAIDA_MANUAL`) até 3 dias depois.
- **Não marcou nada:** registo tardio para um dia passado (aviso `SEM_MARCACAO`). Para hoje usa sempre os botões.
- **Feriado ou falta justificada:** "Marcar presença" dá 422.
- **Horário mudado a meio do estágio:** cada registo guarda o horário que estava em vigor na entrada, por isso os avisos de dias passados não mudam.
- **Presença no resumo:** `ABERTO` e `FALTA` não contam como presença. A pontualidade de chegada é o número de dias sem `ATRASO` sobre os dias com "Marcar presença".

## 4.6.5 Avaliação: do fim do estágio à nota (Fase 5B)

```mermaid
sequenceDiagram
    autonumber
    actor Su as Supervisor
    actor Es as Estudante
    actor Or as Orientador
    actor Co as Coordenação
    participant API as Backend

    Note over API: estágio passa a CONCLUIDO (tarefa automática)
    Su->>API: GET /avaliacao/ficha (sugestões de assiduidade e pontualidade + prova)
    Su->>API: PUT /avaliacao/ficha (8 critérios 1–5) · POST /ficha/submeter (até fim + 7 dias)
    Es->>API: GET /avaliacao/ficha (para juntar ao relatório)
    Es->>API: POST /avaliacao/relatorio-final (PDF, até fim + 15 dias)
    Or->>API: GET /relatorio-final/ficheiro
    Or->>API: PUT /avaliacao/classificacao (a–g, 0–20, parecer)
    Or->>API: POST /avaliacao/fechar
    API->>API: regras pela ordem · h = ficha × 4 · nota = média pesada · ≥ 10 aprovado · < 80 h reprovado
    API-->>Or: FECHADA (nota, resultado)
    Es->>API: GET /avaliacao (vê a nota e o parecer)
    opt erro detetado
        Co->>API: POST /avaliacao/reabrir {motivo}
        Or->>API: corrige e fecha de novo
    end
```

**Casos especiais:**
- **Supervisor não submete a ficha até ao prazo:** o orientador pode fechar com `semFicha`, sem o critério h) e com os pesos reajustados.
- **Estudante não entrega o relatório até ao prazo:** fecha com `semRelatorio`, como **REPROVADO**, "Relatório não entregue.".
- **Menos de 80 h validadas:** a nota é calculada, mas o resultado é **REPROVADO**, com o motivo.
- **Estágio interrompido:** não é avaliado.

## 4.6.6 Estágio externo

```mermaid
stateDiagram-v2
    [*] --> PENDENTE: estudante envia o comprovativo e o horário da empresa
    PENDENTE --> APROVADO: coordenação aprova e escolhe o orientador
    PENDENTE --> REJEITADO: coordenação rejeita (motivo)
    PENDENTE --> CANCELADO: estudante cancela
```

1. O estudante conseguiu estágio numa empresa fora do sistema. Envia o comprovativo (PDF), o NIF e o horário que a empresa definiu. Enquanto o pedido está pendente ou aprovado, não vê vagas nem se candidata.
2. A coordenação vê a fila (com aviso se o NIF for de uma empresa parceira) e aprova com um orientador: nasce uma empresa `EXTERNA` (sem conta) e um estágio `externo`, sem vaga nem candidatura; as candidaturas ativas do estudante são retiradas.
3. O orientador confirma o horário (sem isso o estágio não começa) e marca os seus horários de acompanhamento, fora do horário na empresa.
4. O estágio começa e termina como os outros. O orientador faz o papel do supervisor e da empresa no plano: escreve o plano de atividades, valida o diário e as entregas, e gere os dias especiais.
5. No fim, o estudante entrega o relatório; o orientador classifica a)–g) e fecha. **Não há ficha da empresa** (desde 2026-12-16): a nota sai só de a)–g).

### Estágio já concluído (2026-11-21)

1. O estudante escolhe "O estágio já terminou": indica a empresa, as datas (terminado no ano letivo ativo ou no anterior) e as horas (≥ 80) e envia a declaração e o relatório final com a ficha da empresa anexada (modelo nos documentos de apoio).
2. A coordenação vê os dois PDF, confirma a ficha e as horas, e aprova com um orientador: o estágio nasce `CONCLUIDO`, **sem acompanhamento**, com a avaliação aberta e o relatório entregue. O orientador é avisado.
3. O orientador classifica a)–g), escreve o parecer e fecha; a nota sai só de a)–g) (sem ficha da empresa, desde 2026-12-16). Se o relatório estiver incompleto ou ilegível, **devolve-o** com motivo; o estudante envia a versão corrigida.

### Estágio interno (2026-11-23)

1. A coordenação grava o **plano do curso** (Configuração › Cursos): módulos com horas e atividades.
2. Em Estágios, cria o estágio interno: estudante (curso com plano), professor, setor do INSUTEC, local, horário e início. O sistema propõe a data de fim (o mais tarde de «plano terminado» e «80 h»).
3. O plano do curso é copiado para o estágio, com os prazos calculados pelas horas e pelo horário. O estudante e o professor são avisados.
4. O estágio começa como os outros (pendências do estudante incluídas, sem supervisor nem confirmação do horário); no arranque, os prazos contam a partir do início efetivo. Mudar o horário ou marcar um feriado recalcula os prazos calculados.
5. O professor acompanha como o orientador no externo e preenche a ficha diretamente; relatório, classificação e fecho como nos outros estágios.

## 4.6.7 Notificações: como nasce um aviso (Fase 6)

```mermaid
sequenceDiagram
    autonumber
    actor S as Supervisor
    participant Serv as RegistoService
    participant BD as Base de dados
    participant Ouv as AvisosEstagio (ouvinte)
    participant Not as NotificacaoService
    participant SSE as CanalTempoReal
    participant Fila as FilaEmailJob
    actor E as Estudante

    S->>Serv: POST /registos/{id}/devolver
    Serv->>BD: grava o registo DEVOLVIDO
    Serv->>Serv: publica RegistoAvaliado(id, falta=false, autor)
    Serv-->>S: 200
    Note over Serv,BD: commit
    BD-->>Ouv: só depois do commit
    Ouv->>BD: lê o registo, o estágio e o estudante (transação nova)
    Ouv->>Not: REGISTO_DEVOLVIDO para o estudante (★ email)
    Not->>BD: grava o aviso (email PENDENTE)
    Not->>SSE: depois do commit do aviso
    SSE-->>E: event: notificacao
    Fila->>BD: de 30 em 30 s, pendentes
    Fila-->>E: email (Brevo)
```

1. **Cada módulo só anuncia o que aconteceu.** O serviço publica um evento curto (os ids e quem fez a ação) e não sabe nada de avisos nem de emails. O histórico do estágio e o da avaliação publicam um evento por cada linha que escrevem, por isso quase todos os acontecimentos do estágio ficam cobertos de uma vez.
2. **O ouvinte só corre depois do commit.** Se a operação for desfeita (por exemplo, um erro a meio), o evento desaparece com ela e ninguém é avisado de uma coisa que não aconteceu.
3. **O ouvinte trabalha numa transação nova e apanha os seus erros.** A operação original já está gravada e a resposta já foi enviada; um problema a montar o aviso fica só no log.
4. **O serviço de avisos** retira quem fez a ação, junta os repetidos, grava o aviso e, se o tipo for importante (★) e a conta estiver ativa, deixa o email `PENDENTE`.
5. **Tempo real:** depois do commit do aviso, o `CanalTempoReal` envia-o às ligações SSE abertas desse utilizador (até 5 abas). Quem não estiver ligado vê-o ao abrir a aplicação, porque está na base.
6. **Email:** o `FilaEmailJob` envia os pendentes de 30 em 30 s. Se o envio falhar, tenta de novo ao fim de 1 e de 5 minutos; à terceira falha marca `FALHOU`. Com o email desligado, os pendentes passam a `NAO_APLICAVEL`.
7. **Credenciais** são a exceção: saem logo, no próprio pedido, depois de a conta ficar gravada, porque a resposta precisa de saber se o email seguiu (se não seguiu, mostra a senha).
8. **Lembrete das ofertas:** de hora a hora, o `LembreteOfertasJob` avisa o estudante das ofertas que expiram nas próximas 24 h. A `referencia` (`candidatura:42`) garante um só lembrete por oferta.

## 4.6.8 Repor a senha de um ADMIN (link de redefinição)

```mermaid
sequenceDiagram
    autonumber
    actor A as ADMIN A
    participant API as Backend
    actor B as ADMIN B
    A->>API: POST /api/usuarios/{B}/repor-senha
    API->>API: É ADMIN? Não é o próprio? Email ligado?
    API->>API: Anula links pendentes de B · gera token (32 bytes) · guarda só o SHA-256 (24 h)
    API-->>B: Email com FRONTEND_URL/redefinir-senha?token=…
    API-->>A: 200 · senhaTemporaria null · credenciaisEnviadas true
    Note over B: A senha antiga continua a funcionar
    B->>API: POST /api/auth/redefinir-senha {token, novaSenha}
    API->>API: Hash existe, não usado, não anulado, não expirado? Senha com 12+?
    API-->>B: 204 · link usado · bloqueio limpo · SENHA_ALTERADA
```

- Quem repõe nunca vê senha nem link. Sem email ligado → 422; se o email falhar → 502 e nada fica gravado.
- As outras contas continuam com a senha temporária ([4.2](#42-ciclo-de-vida-de-uma-conta-criada-por-outra-pessoa)).

## 4.6.9 Falha numa tarefa em segundo plano (alerta ao ADMIN)

```mermaid
sequenceDiagram
    autonumber
    participant J as Tarefa (IA, estágios, prazos, email)
    participant F as FalhasService
    participant DB as falha_sistema
    actor A as ADMIN
    J->>J: Erro (o log.warn fica)
    J->>F: registar(tipo, chave, descrição, mensagem)
    F->>DB: Transação própria: abre a falha ou sobe o contador da que está em aberto
    alt Linha nova e nenhum aviso deste tipo na última hora
        F-->>A: Aviso FALHA_SISTEMA no sino (+ email, exceto falhas de email)
    end
    A->>DB: Página Serviços → "Marcar como resolvida" (POST /api/admin/falhas/{id}/resolver)
```

- A IA em baixo só regista ao fim de 30 min seguidos e resolve-se sozinha quando volta. Ver [api/falhas.md](api/falhas.md).

## 4.6.10 Plano de atividades ajustado: do Plano Base à atividade concluída

```mermaid
sequenceDiagram
    autonumber
    actor Emp as Empresa
    actor Can as Candidato / Estagiário
    actor Sup as Supervisor
    participant API as Backend
    Emp->>API: Plano Base por etapas (PUT /planos-modelo/{id}) e PUT /vagas/{id}/plano-base
    Can->>API: GET /vagas/{id} — vê objetivos, competências e fases
    Emp->>API: Prepara o estágio com as datas → Plano Base aplicado sozinho
    API->>API: Estágio começa → plano formalizado (alterações pedem justificação)
    Sup->>API: POST /atividades/{id}/tarefas (com justificação)
    Can->>API: Marca tarefas → Em execução · POST /submeter → Aguarda validação
    alt Validar
        Sup->>API: /validar → Concluída
    else Pedir correções
        Sup->>API: /pedir-correcoes → Em correção (aviso ★)
        Can->>API: /submeter (nova versão; a anterior fica)
    else Não validar
        Sup->>API: /rejeitar → Rejeitada · depois /novo-prazo
    end
```

## 4.6.11 Relatório da empresa (descarregar)

```mermaid
sequenceDiagram
    autonumber
    actor E as Empresa
    participant C as RelatoriosController
    participant D as RelatorioEmpresaService
    participant Q as RelatorioEmpresaRepository
    participant G as DocumentoEmpresa
    E->>C: GET /api/relatorios/empresa?de&ate&formato
    C->>C: Período válido? (início ≤ fim, ≤ 366 dias, fim ≤ hoje) — senão 422
    C->>D: recolher(empresa, de, ate)
    D->>Q: pendentes, estágios, movimento, vagas (SQL)
    D->>D: Prioridades, assiduidade (AcompanhamentoService), síntese
    C->>G: pdf (XHTML → OpenHTMLtoPDF) ou xlsx (FastExcel)
    C->>C: Registo de acessos RELATORIO_EMITIDO
    C-->>E: Ficheiro em anexo (Relatorio_<Empresa>_<de>_<ate>.pdf|xlsx)
```

- Ver [api/relatorios.md](api/relatorios.md).

**Envio semanal (passo 2):**

```mermaid
sequenceDiagram
    autonumber
    participant J as EnvioSemanalJob (segunda, 07:00–23:00)
    participant N as NotificacaoService
    participant F as FilaEmailJob
    participant M as EmailRelatorioSemanal
    actor E as Responsável da empresa
    J->>J: Email ligado? Empresas com processos na semana anterior
    J->>N: Aviso RELATORIO_SEMANAL (referência única por empresa e semana)
    F->>M: montar(aviso): recolher dados, PDF resumido
    F->>E: Email formal com o PDF anexo (3 tentativas; falha → ADMIN)
```

**Relatórios da coordenação (passos 3a, 3b e 3c):**

```mermaid
sequenceDiagram
    autonumber
    actor C as Coordenação
    participant R as RelatoriosController
    participant A as AmbitoService
    participant X as DocumentoPauta | DocumentoMapa | … | DocumentoDocumentacao
    C->>R: GET /api/relatorios/coordenacao/{tipo}?anoLetivoId&cursoId&mes&formato
    R->>A: Ano letivo (ativo por omissão) e curso da instituição
    opt Mensal (geral, estudantes, orientadores)
        R->>A: doMes: o mês pedido ou o atual, dentro do ano letivo — senão 422
    end
    R->>X: pdf(âmbito) ou xlsx(âmbito)
    X->>X: Relatorio…Service (regras) → Relatorio…Repository (SQL)
    R->>R: Registo de acessos RELATORIO_EMITIDO
    R-->>C: Ficheiro em anexo (<Título>_<ano>[_<Curso>].pdf|xlsx)
```

**Declaração de Orientação (passo 3b):**

```mermaid
sequenceDiagram
    autonumber
    actor C as Coordenação
    participant R as RelatoriosController
    participant A as AmbitoService
    participant D as DeclaracaoOrientacaoService
    C->>R: GET /api/relatorios/coordenacao/declaracao-orientacao/{orientadorId}?anoLetivoId
    R->>A: Ano letivo (ativo por omissão) da instituição
    R->>D: emitir(orientador, âmbito)
    D->>D: DeclaracaoOrientacaoRepository (SQL) → DocumentoDeclaracao → PDF
    alt Orientador de outra instituição ou inexistente
        D-->>C: 404 Orientador não encontrado.
    else Sem estágios do ano concluídos com avaliação fechada
        D-->>C: 422 Este orientador não tem estágios concluídos e avaliados no ano letivo.
    else
        R->>R: Registo de acessos RELATORIO_EMITIDO
        R-->>C: Declaracao_de_Orientacao_<Nome>_<ano>.pdf
    end
```

## 4.6.12 Carta de estágio digital

```mermaid
sequenceDiagram
    autonumber
    actor A as Estudante
    actor C as Coordenação de Estágios
    actor K as Coordenador do curso
    participant S as Sistema
    actor E as Entidade
    A->>S: POST /api/cartas (entidade, destinatário) — condições, até 5
    S-->>C: Aviso CARTA_PEDIDA
    C->>S: POST /cartas/{id}/triar (orientador) ou /recusar
    S-->>K: Aviso CARTA_PARA_ASSINAR (email)
    K->>S: POST /cartas/{id}/assinar ou /devolver
    S->>S: Número, código, PDF (assinatura + carimbo + QR), selo PAdES se houver certificado, guardar
    S-->>A: Email CARTA_EMITIDA com a carta em anexo
    A->>E: Entrega a carta
    E->>S: Lê o QR → GET /api/publico/cartas/{codigo} (sem login)
    S-->>E: Válida / Anulada / Expirada, com os dados mínimos
```

- Ver [api/cartas.md](api/cartas.md).

## 4.6.13 Painel da coordenação E4 (2026-12-21)

- Um pedido (`GET /api/painel/coordenacao`) traz todos os números; cada um abre a lista que o contou, com o mesmo filtro e as mesmas datas do ano letivo. Ver [api/painel.md](api/painel.md#números-do-painel-e4-2026-12-21).

## 4.7 Gravação de ficheiros (CV e documentos)

```mermaid
flowchart TD
    A[Pedido multipart com campo 'ficheiro'] --> B{Tamanho ≤ 5 MB?}
    B -- não --> X1[413 · O ficheiro excede o limite de 5 MB.]
    B -- sim --> C{Vazio?}
    C -- sim --> X2[422 · O ficheiro está vazio.]
    C -- não --> D{Content-Type application/pdf<br/>e começa por %PDF- ?}
    D -- não --> X3[422 · Só são aceites ficheiros PDF.]
    D -- sim --> E[Grava em STORAGE_DIR/pasta/ano/uuid.pdf<br/>e calcula o SHA-256]
    E --> F[Regista os metadados na tabela ficheiro]
    F --> G{Transação}
    G -- commit --> H[Apaga do disco o ficheiro antigo, se houve substituição]
    G -- rollback --> I[Apaga do disco o ficheiro novo]
```

## 4.8 Arranque da aplicação

1. Lê `application.yaml` e o `.env`.
2. Valida a chave JWT (Base64, ≥ 32 bytes), senão não arranca.
3. **Flyway** aplica as migrations em falta (V1…V12).
4. **Hibernate** valida que as entidades batem com o esquema (`ddl-auto: validate`), senão não arranca.
5. **InicializadorAdministrador**: se as 3 variáveis `BOOTSTRAP_ADMIN_*` estiverem preenchidas e ainda não existir nenhum ADMIN, cria-o com troca de senha obrigatória. Se só algumas estiverem preenchidas, a aplicação não arranca.
6. Fica à escuta na porta `SERVER_PORT` (8080 por omissão).

## 4.6.14 Percurso dos estudantes (2026-12-21)

- O ano letivo só guarda os prazos comuns: Registo e documentação, Candidaturas e, opcionalmente, «Notas fechadas até» (V38). A preparação, os estágios e a avaliação acontecem nas datas de cada empresa.
- O painel conta onde está cada estudante ativo com curso (`percurso`): sem candidatura, a candidatar-se, em preparação, a decorrer, concluído à espera da nota, avaliado. Cada parte abre a lista com as mesmas condições (ver [api/painel.md](api/painel.md)).
- O próximo prazo do painel passa pelo Registo, pelas Candidaturas e pelas notas fechadas.
