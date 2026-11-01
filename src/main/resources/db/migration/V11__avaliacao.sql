-- Avaliação do estágio segundo o regulamento do INSUTEC:
-- ficha oficial da empresa + relatório final classificado pelo orientador.

CREATE TABLE avaliacao (
    id               BIGSERIAL PRIMARY KEY,
    estagio_id       BIGINT      NOT NULL UNIQUE REFERENCES estagio(id) ON DELETE CASCADE,
    estado           VARCHAR(20) NOT NULL,
    nota_final       NUMERIC(4, 1),
    resultado        VARCHAR(20),
    motivo_resultado VARCHAR(300),
    sem_ficha        BOOLEAN     NOT NULL DEFAULT FALSE,
    parecer          VARCHAR(4000),
    horas_validadas  NUMERIC(6, 1),
    fechada_em       TIMESTAMPTZ,
    fechada_por_id   BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    criada_em        TIMESTAMPTZ NOT NULL,
    versao           BIGINT      NOT NULL DEFAULT 0
);

-- Ficha oficial da empresa: 8 critérios de 1 a 5, com sugestões automáticas de assiduidade e pontualidade.
CREATE TABLE ficha_empresa (
    id                    BIGSERIAL PRIMARY KEY,
    avaliacao_id          BIGINT      NOT NULL UNIQUE REFERENCES avaliacao(id) ON DELETE CASCADE,
    desempenho            INT CHECK (desempenho BETWEEN 1 AND 5),
    rigor_iniciativa      INT CHECK (rigor_iniciativa BETWEEN 1 AND 5),
    dominio_tecnico       INT CHECK (dominio_tecnico BETWEEN 1 AND 5),
    trabalho_equipa       INT CHECK (trabalho_equipa BETWEEN 1 AND 5),
    assiduidade           INT CHECK (assiduidade BETWEEN 1 AND 5),
    pontualidade          INT CHECK (pontualidade BETWEEN 1 AND 5),
    relacoes_humanas      INT CHECK (relacoes_humanas BETWEEN 1 AND 5),
    responsabilidade      INT CHECK (responsabilidade BETWEEN 1 AND 5),
    sugestao_assiduidade  INT,
    sugestao_pontualidade INT,
    comentario            VARCHAR(2000),
    resultado             NUMERIC(2, 1),
    horas_total           NUMERIC(6, 1),
    submetida_em          TIMESTAMPTZ,
    fora_do_prazo         BOOLEAN     NOT NULL DEFAULT FALSE,
    supervisor_id         BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    atualizada_em         TIMESTAMPTZ NOT NULL
);

CREATE TABLE relatorio_estagio (
    id                    BIGSERIAL PRIMARY KEY,
    avaliacao_id          BIGINT      NOT NULL REFERENCES avaliacao(id) ON DELETE CASCADE,
    tipo                  VARCHAR(20) NOT NULL,
    ficheiro_id           BIGINT      NOT NULL REFERENCES ficheiro(id),
    entregue_em           TIMESTAMPTZ NOT NULL,
    no_prazo              BOOLEAN     NOT NULL,
    comentario_orientador VARCHAR(2000),
    comentado_em          TIMESTAMPTZ,
    UNIQUE (avaliacao_id, tipo)
);

-- Critérios a)–h) do artigo 5.º do regulamento, de 0 a 20.
CREATE TABLE classificacao_criterio (
    id           BIGSERIAL PRIMARY KEY,
    avaliacao_id BIGINT        NOT NULL REFERENCES avaliacao(id) ON DELETE CASCADE,
    criterio     VARCHAR(1)    NOT NULL,
    nota         NUMERIC(3, 1) NOT NULL CHECK (nota BETWEEN 0 AND 20),
    comentario   VARCHAR(1000),
    UNIQUE (avaliacao_id, criterio)
);

CREATE TABLE avaliacao_historico (
    id           BIGSERIAL PRIMARY KEY,
    avaliacao_id BIGINT        NOT NULL REFERENCES avaliacao(id) ON DELETE CASCADE,
    evento       VARCHAR(30)   NOT NULL,
    autor_id     BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    detalhe      VARCHAR(1000),
    criado_em    TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_avaliacao_historico ON avaliacao_historico(avaliacao_id);
