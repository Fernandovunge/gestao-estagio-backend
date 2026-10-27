# Fase 3 — Compatibilidade e recomendações (IA)

Data: 2026-10-27 · Estado: desenho aprovado em conversa, aguarda revisão desta especificação

## Objetivo

Calcular a **compatibilidade** entre um estudante e uma vaga (0–100 %), explicada
por componentes, para:
- o estudante receber **recomendações** ("vagas mais compatíveis contigo");
- a empresa **ordenar os candidatos** de uma vaga e ver o detalhe de cada um.

Decisões tomadas em conversa:
- **Arquitetura A pura.** O Python só transforma texto em vetores e extrai o texto
  dos CVs. Não guarda estado nem acede à base. O Spring guarda os vetores em
  pgvector, o PostgreSQL calcula a semelhança e o Spring compõe a pontuação.
  Nenhum pedido de um utilizador espera pelo Python.
- **Pontuação composta (opção B)** com quatro componentes e pesos configuráveis.
  Ver §5.
- **Vetores calculados em segundo plano.** Se o Python estiver desligado, nada
  falha e a compatibilidade fica "a calcular".
- **O Python extrai o texto do CV** com `pypdf`. O Spring guarda o texto e
  reutiliza-o.
- **A empresa só vê a compatibilidade de quem se candidatou.** A procura de
  talentos (a empresa ver estudantes recomendados, com consentimento) fica adiada.

## Fora do âmbito

- Verificação de documentos por IA (precisa de OCR; mais tarde).
- Procura de talentos.
- Notificações de "nova vaga compatível" (Fase 6).
- Treinar ou afinar modelos.

## 1. Serviço Python `gestao-estagios-ia`

**Localização:** `~/Projetos/Python_projects/Gestao-estagios/gestao-estagios-ia/`.
Fica ao lado do backend e do frontend e tem o seu próprio repositório git.

**Ambiente:**
- Corre no venv já existente, `~/Projetos/Python_projects/.venv` (Python 3.12).
- `requirements.txt` com versões fixas: `fastapi`, `uvicorn`,
  `sentence-transformers`, `pypdf`, `python-multipart`, `pytest`, `httpx`.

**Estrutura:**
```
gestao-estagios-ia/
  app/
    main.py         # FastAPI, rotas
    config.py       # variáveis de ambiente
    modelo.py       # carrega o modelo, textos → vetores (com blocos)
    cv.py           # PDF → texto
    seguranca.py    # verificação da chave
  tests/
  requirements.txt
  .env.example
  README.md
```

**Configuração (variáveis de ambiente, com `.env` opcional):**

| Variável | Padrão | Para quê |
|---|---|---|
| `IA_CHAVE_SERVICO` | — (obrigatória) | Chave partilhada com o Spring |
| `IA_MODELO` | `paraphrase-multilingual-MiniLM-L12-v2` | Modelo sentence-transformers |
| `IA_DISPOSITIVO` | `auto` | `auto` (GPU se houver), `cuda` ou `cpu` |

Arranque: `uvicorn app.main:app --host 127.0.0.1 --port 8001`. Se
`IA_CHAVE_SERVICO` faltar, o serviço não arranca e diz porquê.

### Rotas

Todas, exceto `/v1/saude`, exigem o cabeçalho `X-Chave-Servico`. Sem ele, ou com
uma chave errada, a resposta é **401** `{"detail": "Chave de serviço inválida."}`.

**`GET /v1/saude`**
```json
{ "estado": "ok", "modelo": "paraphrase-multilingual-MiniLM-L12-v2", "dimensao": 384, "dispositivo": "cuda" }
```

**`POST /v1/vetores`**

Pedido:
```json
{ "textos": ["texto 1", "texto 2"] }
```
Resposta:
```json
{ "modelo": "paraphrase-multilingual-MiniLM-L12-v2", "dimensao": 384, "vetores": [[0.01, ...], [...]] }
```
- **Limites do pedido:** de 1 a 64 textos, cada um não vazio e com no máximo
  50 000 caracteres. Fora disso → **422**.
- **Normalização:** os vetores vêm normalizados (comprimento 1), na mesma ordem dos
  textos.
- **Textos longos:** o modelo só lê os primeiros ~128 *tokens*. Por isso cada texto
  é partido em blocos de até 128 *tokens*, medidos com o *tokenizer* do modelo, com
  sobreposição de 16. Os vetores dos blocos são somados por média e o resultado é
  normalizado outra vez.

**`POST /v1/cv/texto`** (multipart, campo `ficheiro`)
```json
{ "texto": "…", "paginas": 2, "legivel": true }
```
- **Limpeza:** o texto extraído com `pypdf` fica com espaços normalizados e é
  cortado a 50 000 caracteres.
- **Quando é legível:** `legivel = true` quando o texto tem pelo menos
  100 caracteres que não são espaços. Um PDF digitalizado sem texto dá
  `legivel: false` e `texto: ""`.
- **Erros:** um ficheiro que não é um PDF, um PDF danificado ou um PDF cifrado
  → **422** `{"detail": "Não foi possível ler o PDF."}`. Um ficheiro com mais de
  5 MB → **413**.

## 2. Dados no Spring — migration `V13__compatibilidade_ia.sql`

```sql
-- Competências pedidas pela vaga
CREATE TABLE vaga_competencia (
  vaga_id        BIGINT   NOT NULL REFERENCES vaga(id) ON DELETE CASCADE,
  competencia_id BIGINT   NOT NULL REFERENCES competencia(id),
  obrigatoria    BOOLEAN  NOT NULL,
  nivel_minimo   SMALLINT NOT NULL CHECK (nivel_minimo BETWEEN 1 AND 5),
  PRIMARY KEY (vaga_id, competencia_id)
);

-- Cursos-alvo (opcional)
CREATE TABLE vaga_curso_alvo (
  vaga_id  BIGINT NOT NULL REFERENCES vaga(id) ON DELETE CASCADE,
  curso_id BIGINT NOT NULL REFERENCES curso(id),
  PRIMARY KEY (vaga_id, curso_id)
);

ALTER TABLE estudante
  ADD COLUMN aceita_deslocar      BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN cv_texto             TEXT,
  ADD COLUMN cv_texto_legivel     BOOLEAN,
  ADD COLUMN cv_texto_ficheiro_id BIGINT REFERENCES ficheiro(id) ON DELETE SET NULL;

-- Vetores (uma tabela para todos os tipos)
CREATE TABLE vetor_ia (
  tipo                 VARCHAR(20) NOT NULL,   -- ESTUDANTE | VAGA | VAGA_AREA | CURSO
  entidade_id          BIGINT      NOT NULL,
  vetor                vector(384),
  estado               VARCHAR(20) NOT NULL,   -- PENDENTE | ATUALIZADO | SEM_TEXTO | ERRO
  modelo               VARCHAR(120),
  hash_texto           VARCHAR(64),
  tentativas           SMALLINT    NOT NULL DEFAULT 0,
  proxima_tentativa_em TIMESTAMPTZ,
  ultimo_erro          TEXT,
  atualizado_em        TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (tipo, entidade_id)
);
CREATE INDEX idx_vetor_ia_pendentes ON vetor_ia (estado, proxima_tentativa_em);
CREATE INDEX idx_vetor_ia_vagas ON vetor_ia USING hnsw (vetor vector_cosine_ops)
  WHERE tipo = 'VAGA';
```
(Os nomes exatos das tabelas e colunas de `ficheiro`, `competencia` e `curso` são
confirmados contra V1–V12 no plano.)

- **Leitura e escrita dos vetores:** a entidade JPA `VetorIa` mapeia o estado e
  **não** mapeia a coluna `vetor`. Essa coluna é lida e escrita com
  `JdbcTemplate`, usando `?::vector` a partir do texto `[0.1,0.2,…]`. A razão é que
  o `hibernate-vector` não está disponível no Maven local, que corre sem internet.
- **Validação do Hibernate:** com `ddl-auto: validate`, o Hibernate só verifica as
  colunas mapeadas, por isso a coluna `vetor` não lhe causa erro.
- **Candidatura sem conflito de versão:** `Candidatura` passa a usar
  `@DynamicUpdate`. Assim, a gravação da compatibilidade (feita com `UPDATE`
  direto, sem mexer na versão) não é apagada por uma gravação feita ao mesmo tempo
  pela empresa ou pelo estudante.

### Textos que geram cada vetor

| Tipo | Texto (as partes vazias são omitidas) |
|---|---|
| `ESTUDANTE` | curso, resumo, `Competências: Java (nível 4), SQL (nível 3)`, `Idiomas: Inglês (B2)` e o `cv_texto` se for legível |
| `VAGA` | título, descrição, requisitos, `Área: <areaFormacao>` e `Competências: Docker, Java` |
| `VAGA_AREA` | `areaFormacao` |
| `CURSO` | nome do curso |

- **Hash do texto:** é o SHA-256 do texto composto.
- **Quando não se chama o Python:** se o hash e o modelo forem iguais aos guardados
  e já existir um vetor, a linha passa a `ATUALIZADO` sem chamar o Python.
- **Texto vazio:** dá `SEM_TEXTO`, sem vetor.

## 3. Cálculo em segundo plano

### Marcar como pendente

`MarcadorVetores.marcar(tipo, id)` faz um *upsert* da linha com `estado = PENDENTE`,
`tentativas = 0` e `proxima_tentativa_em = null`. É chamado na mesma transação de:

| Acontecimento | Marca |
|---|---|
| Estudante grava o perfil, as competências, os idiomas ou o CV (envio ou remoção), ou a coordenação muda o curso | `ESTUDANTE` |
| Empresa cria a vaga, ou grava as competências ou os cursos-alvo dela | `VAGA` e `VAGA_AREA` |
| Curso criado ou com o nome alterado | `CURSO` |

### Tarefa `ProcessadorVetoresJob`

É uma tarefa `@Scheduled(fixedDelayString = app.ia.intervalo-ms)`, com 10 000 ms
por omissão. Em cada execução:

1. **Desligada?** Se `app.ia.chave` estiver vazia, a IA está desligada e a tarefa
   não faz nada.
2. **Escolher as linhas.** Lê até `app.ia.lote` (20) linhas `PENDENTE` com
   `proxima_tentativa_em` nula ou já passada, pela ordem de `atualizado_em`, com
   `FOR UPDATE SKIP LOCKED`.
3. **Extrair o CV, se for preciso.** Num `ESTUDANTE` com CV em que
   `cv_texto_ficheiro_id ≠ cv_ficheiro_id`, chama `POST /v1/cv/texto` e grava
   `cv_texto`, `cv_texto_legivel` e `cv_texto_ficheiro_id`. Um estudante sem CV
   fica com o texto limpo.
4. **Compor o texto e o hash** (§2) e separar os casos `SEM_TEXTO` e "sem
   alterações".
5. **Calcular os vetores.** Chama `POST /v1/vetores` uma vez, com os textos que
   faltam, e grava os vetores, o modelo e o hash com o estado `ATUALIZADO`.
6. **Recalcular as candidaturas.** Para cada `ESTUDANTE` ou `VAGA` tratado
   (incluindo os que ficaram "sem alterações"), recalcula a compatibilidade das
   candidaturas ativas (`SUBMETIDA`, `EM_ENTREVISTA`, `APROVADA`) desse estudante
   ou vaga, e grava-a em `candidatura.compatibilidade`.

**Falhas:**
- **Python inalcançável** (ligação recusada, *timeout* ou 5xx): a tarefa pára a
  execução e **não** conta tentativas, porque a culpa não é das linhas. Escreve um
  aviso no registo no máximo uma vez a cada 5 minutos.
- **Resposta 4xx de uma linha** (por exemplo, um CV ilegível dá 422):
  - nesse caso o estudante continua sem texto do CV (`cv_texto_legivel = false`)
    e o vetor é calculado com o resto do perfil;
  - outros 4xx somam `tentativas + 1`, com
    `proxima_tentativa_em = agora + 10 s × 2^tentativas` (no máximo 10 min);
  - à 5.ª tentativa (`app.ia.max-tentativas`) a linha passa a `ERRO`, com o
    `ultimo_erro` guardado.
- **Modelo ou dimensão inesperados:** se o Python responder com uma dimensão
  diferente de 384 ou com um modelo diferente de `app.ia.modelo`, nada é gravado e
  é registado um erro. Não se misturam vetores de modelos diferentes.

### Configuração `app.ia`

```yaml
app:
  ia:
    url: ${IA_URL:http://127.0.0.1:8001}
    chave: ${IA_CHAVE_SERVICO:}        # vazio = IA desligada
    modelo: paraphrase-multilingual-MiniLM-L12-v2
    timeout-segundos: 30
    intervalo-ms: 10000
    lote: 20
    max-tentativas: 5
    candidatos-recomendacao: 100
    semelhanca-minima: 0.30            # → 0 %
    semelhanca-maxima: 0.85            # → 100 %
    pesos: { semantica: 50, competencias: 30, academico: 10, preferencias: 10 }
    localizacao-ignorar: [angola]
```

## 4. Estado da compatibilidade

Cada cálculo devolve um `estado`:
- **`CALCULADA`:** os vetores de `ESTUDANTE` e `VAGA` estão `ATUALIZADO`, ou um
  deles está `SEM_TEXTO`. Neste caso a componente semântica fica "não avaliada" e
  o resto conta.
- **`A_CALCULAR`:** algum dos dois está `PENDENTE`, `ERRO` ou ainda não existe.
  `compatibilidade = null` e `componentes = []`.

## 5. Pontuação — `CalculadoraCompatibilidade`

É uma classe pura, sem acesso à base e com testes unitários. Recebe os dados já
carregados: a semelhança (cosseno) estudante↔vaga, a semelhança curso↔área,
as competências, os cursos-alvo, a modalidade e a localização.

### Resultado (JSON aprovado)
```json
{
  "estado": "CALCULADA",
  "compatibilidade": 85,
  "componentes": [
    { "chave": "SEMANTICA", "nome": "Semelhança semântica", "peso": 50, "avaliado": true,
      "percentagem": 88, "explicacao": "O teu perfil e a descrição da vaga são muito semelhantes." },
    { "chave": "COMPETENCIAS", "nome": "Competências", "peso": 30, "avaliado": true,
      "percentagem": 80, "explicacao": "Possui 4 de 5 competências obrigatórias. Falta: Docker.",
      "detalhe": {
        "obrigatorias": { "total": 5, "possui": ["Java","SQL","Git","Spring"], "faltam": ["Docker"] },
        "desejaveis":   { "total": 2, "possui": ["Angular"], "faltam": ["Kubernetes"] },
        "abaixoDoNivel": [ { "nome": "SQL", "nivelPedido": 4, "nivelEstudante": 3 } ]
      } },
    { "chave": "ACADEMICO", "nome": "Alinhamento académico", "peso": 10, "avaliado": true,
      "percentagem": 100, "explicacao": "O curso Engenharia Informática está entre os cursos indicados pela empresa." },
    { "chave": "PREFERENCIAS", "nome": "Preferências de trabalho", "peso": 10, "avaliado": true,
      "percentagem": 75, "explicacao": "Híbrida em Luanda; preferes Remoto mas aceitas deslocar-te." }
  ],
  "calculadoEm": "2026-10-27T10:00:00Z"
}
```

- **Total:** `compatibilidade = round( Σ(peso × percentagem) / Σ peso )`, somando
  só as componentes com `avaliado = true`. Os pesos das que não foram avaliadas
  são redistribuídos desta forma.
- **Componente não avaliada:** fica com `avaliado: false`,
  `percentagem: null` e uma explicação, por exemplo
  `"A vaga não indica competências."`.
- **Arredondamentos:** as percentagens são inteiros de 0 a 100. Em
  `candidatura.compatibilidade` guarda-se o total com 2 casas decimais.
- **Pessoa gramatical:** as explicações usam a 2.ª pessoa quando é o estudante a
  ver ("o teu perfil") e a 3.ª quando é a empresa ("o perfil do estudante").
  A calculadora recebe um parâmetro `Leitor { ESTUDANTE, EMPRESA }`.

### SEMANTICA

`p = clamp((cos − 0,30) / (0,85 − 0,30), 0, 1) × 100`.

| Percentagem | Explicação |
|---|---|
| ≥ 75 | "muito semelhantes" |
| ≥ 50 | "semelhantes" |
| ≥ 25 | "pouco semelhantes" |
| < 25 | "muito diferentes" |

Com o vetor do estudante em `SEM_TEXTO`, a componente não é avaliada:
`"Perfil sem dados suficientes para comparar."`

### COMPETENCIAS

- **Pontos:** cada competência pedida vale um máximo de 2 pontos se for
  obrigatória e 1 se for desejável.
- **Quanto se ganha:**

  | Situação do estudante | Pontos |
  |---|---|
  | Tem a competência com `nivel ≥ nivelMinimo` | o máximo |
  | Tem a competência abaixo do nível | metade do máximo, e entra em `abaixoDoNivel` |
  | Não tem a competência | 0 |

- **Percentagem:** `pontos / máximo × 100`.
- **Explicação:** `"Possui X de Y competências obrigatórias."`, mais
  `" Falta: A, B."` quando faltam algumas, e mais
  `" Desejáveis: X de Y."` quando a vaga tem desejáveis.
- **Vaga sem competências:** a componente não é avaliada.

### ACADEMICO

| Situação | Percentagem | Explicação |
|---|---|---|
| Estudante sem curso | 0 (avaliado) | "Curso não indicado no perfil." |
| Curso está nos cursos-alvo | 100 | "O curso X está entre os cursos indicados pela empresa." |
| Caso contrário | semelhança `CURSO`↔`VAGA_AREA`, com a mesma reescala da semântica | "Curso X comparado com a área Y: N%." |

Se os vetores de `CURSO` ou de `VAGA_AREA` não estiverem `ATUALIZADO`, e o curso
não estiver nos cursos-alvo, a componente não é avaliada:
`"A comparar o curso com a área da vaga."`

### PREFERENCIAS

A percentagem é a média das duas metades avaliadas. Se nenhuma for avaliada, a
componente também não é.

**Metade da modalidade** (`disponibilidade` do estudante comparada com a
`modalidade` da vaga):

| Situação | Percentagem |
|---|---|
| Iguais | 100 |
| Uma das duas é `HIBRIDO` e a outra não | 50 |
| `PRESENCIAL` contra `REMOTO` | 0, ou 50 se `aceitaDeslocar` |
| Estudante sem disponibilidade | metade não avaliada |

**Metade da localização:**

| Situação | Percentagem |
|---|---|
| Vaga `REMOTO` | 100 |
| A localização do estudante ou da vaga está em falta | metade não avaliada |
| Coincidem | 100 |
| Não coincidem | 0, ou 50 se `aceitaDeslocar` |

- **Como se comparam as localizações:** os dois textos são partidos por vírgulas.
  Cada parte é normalizada com `NormalizadorCompetencia.chave`, e as partes que
  estão em `localizacao-ignorar` (por exemplo, "angola") são retiradas. As duas
  localizações coincidem se tiverem alguma parte em comum. Por exemplo, "Luanda"
  coincide com "Patrice Lumumba, Luanda, Angola".
- **Explicação:** é montada com a modalidade e a cidade da vaga, a preferência do
  estudante e, quando conta, a frase "aceita deslocar-se".

## 6. Rotas no Spring

### Vaga (empresa dona; a vaga tem de estar em `RASCUNHO` ou `PUBLICADA`)

**`PUT /api/vagas/{id}/competencias`**

Pedido:
```json
{ "competencias": [ { "competenciaId": 3, "obrigatoria": true, "nivelMinimo": 3 } ] }
```
- **Regras:** no máximo 30 competências, sem repetidas, todas do catálogo e com o
  nível entre 1 e 5. Uma lista vazia apaga as competências.
- **Resposta:** a lista gravada, com o nome de cada competência.
- **Erros:**
  - vaga de outra empresa → 404;
  - vaga `ENCERRADA` → 422 `"Não é possível alterar uma vaga encerrada."`;
  - competência inexistente → 422 `"Competência <id> não existe."`;
  - competência repetida → 422 `"Competência repetida: <nome>."`

**`PUT /api/vagas/{id}/cursos-alvo`**

Pedido:
```json
{ "cursoIds": [1, 4] }
```
Os cursos têm de existir e estar ativos. As regras de acesso e de estado são as
mesmas da rota anterior.

**`GET /api/vagas/{id}`:** passa a incluir `competencias` (nome, obrigatoria,
nivelMinimo) e `cursosAlvo` (id, nome).

### Estudante

- **`aceitaDeslocar`:** novo campo do perfil, lido e gravado nas rotas de perfil
  que já existem.
- **`GET /api/vagas/recomendadas?page=0&size=10`** (ESTUDANTE, `size` no máximo 50):
  ```json
  { "estado": "PRONTO" | "A_CALCULAR" | "JA_CONFIRMOU",
    "itens": [ { "vaga": { …VagaResponse… }, "compatibilidade": { …§5… } } ],
    "pagina": 0, "tamanho": 10, "total": 37 }
  ```
  - **`JA_CONFIRMOU`:** o estudante tem uma candidatura `CONFIRMADA`. `itens` vem
    vazio.
  - **`A_CALCULAR`:** o vetor do estudante não está `ATUALIZADO` nem `SEM_TEXTO`.
    `itens` vem vazio.
  - **`PRONTO`:** os passos são os seguintes.
    1. **Escolher candidatas.** O pgvector escolhe as
       `candidatos-recomendacao` (100) vagas abertas mais próximas, com o vetor
       `ATUALIZADO` e às quais o estudante ainda não se candidatou. "Aberta" segue
       a regra da Fase 2: vaga `PUBLICADA`, de uma empresa aprovada e ativa, e com
       a data limite igual ou posterior a hoje (fuso Africa/Luanda).
    2. **Pontuar.** Calcula a pontuação completa dessas vagas.
    3. **Ordenar.** Pela compatibilidade, da maior para a menor. Em empate, pela
       `dataPublicacao` mais recente.
    4. **Paginar** em memória.

    Um estudante `SEM_TEXTO` recebe as vagas abertas por ordem de publicação
    (até 100), também pontuadas.
- **`GET /api/vagas/{id}/compatibilidade`** (ESTUDANTE): a vaga tem de estar
  aberta ou ter uma candidatura do próprio estudante. Caso contrário → 404.
  Devolve o JSON do §5.

### Candidaturas

- **`POST /api/vagas/{vagaId}/candidaturas`:** passa a gravar
  `candidatura.compatibilidade` logo ali, se já estiver `CALCULADA`. Senão grava
  `null` e a tarefa periódica preenche-a depois.
- **`GET /api/candidaturas/empresa?…&ordenar=compatibilidade`:** ordena pela
  compatibilidade da maior para a menor, com os nulos no fim e, em empate, por
  `criadoEm`. Sem `ordenar`, mantém a ordem atual.
- **`GET /api/candidaturas/{id}/compatibilidade`:**
  - **Acesso:** o mesmo de `GET /api/candidaturas/{id}`
    (`AcessoCandidatura.paraLeitura`), ou seja, a empresa da vaga, o estudante
    dono ou a coordenação. As frases são escritas para a empresa (`Leitor.EMPRESA`)
    quando o pedido não vem do estudante.
  - **Resposta:** o JSON do §5, calculado no momento. Também atualiza o valor
    guardado se este for diferente e a candidatura estiver ativa.
- **Lista de candidaturas:** a lista de que a empresa já dispõe continua a
  devolver `compatibilidade` (agora preenchida).

### Administração da IA

- **`GET /api/ia/estado`** (ADMIN, INSTITUICAO):
  ```json
  { "ligada": true, "servico": "DISPONIVEL" | "INDISPONIVEL" | "DESLIGADO",
    "modelo": "…", "vetores": { "PENDENTE": 3, "ATUALIZADO": 120, "SEM_TEXTO": 2, "ERRO": 0 } }
  ```
  - **`ligada`:** `true` quando a chave está definida.
  - **`servico`:** resulta de chamar `GET /v1/saude`, com um *timeout* de 2 s.
    Fica `DESLIGADO` quando a IA está desligada.
- **`POST /api/ia/recalcular`** (ADMIN): marca todos os estudantes, vagas e cursos
  como `PENDENTE` (cria as linhas que faltam) e zera as tentativas. Responde
  **202** `{ "marcados": 245 }`.

## 7. Testes

**Python (`pytest`):**
- **Rotas:** a chave falta ou está errada → 401; os limites de `/v1/vetores`
  → 422; a resposta tem a dimensão e a ordem certas e os vetores normalizados;
  `/v1/saude` funciona sem chave.
- **Modelo:** é injetado como dependência, por isso os testes das rotas usam um
  modelo falso e determinístico.
- **Teste com o modelo verdadeiro**, marcado `lento`: "programador Java" fica mais
  perto de "desenvolvedor de software" do que de "enfermeira". Também confirma que
  um texto longo é partido em blocos.
- **CV:** usa PDFs gerados no próprio teste, um com texto e um sem texto, e bytes
  inválidos (que devem dar 422).

**Java (unitários):**
- `CalculadoraCompatibilidade`: cada regra do §5, a redistribuição de pesos, os
  arredondamentos e as duas pessoas gramaticais.
- Composição dos textos e do hash.
- `ProcessadorVetoresJob` com o cliente simulado: os casos sem alterações, o
  Python em baixo sem contar tentativas, a 4xx com espera crescente, a passagem a
  `ERRO`, e o modelo errado sem gravar nada.
- Validações das rotas de competências e de cursos-alvo da vaga.
- Recomendações: os estados `JA_CONFIRMOU` e `A_CALCULAR`, a ordenação e a
  paginação.

**Percurso completo (`scripts/e2e-fase3.sh`):**
- **Arranque:** o Python na porta 8098, com uma chave de teste, e o Spring na
  porta 8099, numa base descartável, com `--app.ia.intervalo-ms=1000`.
- **Percurso:**
  1. Cria uma empresa e duas vagas, uma de Java e uma de enfermagem, ambas com
     competências.
  2. Cria um estudante com perfil Java e um CV em PDF com texto.
  3. Espera que os vetores fiquem `ATUALIZADO`.
  4. Verifica que as recomendações põem a vaga Java em primeiro.
  5. Verifica que o JSON de compatibilidade tem os 4 componentes.
  6. Candidata-o e verifica que a empresa o vê com `compatibilidade` preenchida e
     ordenada.
  7. Verifica `/api/ia/estado`.
- **Python desligado:** o mesmo arranque com o Python parado. O perfil é gravado
  sem erro, as recomendações respondem `A_CALCULAR` e `/api/ia/estado` diz
  `INDISPONIVEL`.

## 8. Documentação

São atualizados:
- `docs/api/` (`vagas.md`, `candidaturas.md`, `estudantes.md` e um novo `ia.md`);
- `02` (tecnologias: pgvector, sentence-transformers, pypdf);
- `03` (arquitetura com o serviço Python);
- `04` (fluxo dos vetores);
- `05` (como instalar e arrancar o Python, e as variáveis);
- `07` (estado);
- o histórico no `README`;
- `rotas.md`.

O `README.md` do `gestao-estagios-ia` explica o arranque e as rotas.
