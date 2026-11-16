-- Plano de atividades da empresa (spec 2026-11-15): substitui as tarefas do supervisor.
-- Só a conta do ADMIN existe na base real; não há tarefas a migrar.

DROP TABLE registo_tarefa;
DROP TABLE tarefa_historico;
DROP TABLE tarefa;

-- Modelos de plano da empresa; o prazo de cada atividade é relativo ao início (dia 1 = data de início).
CREATE TABLE plano_modelo (
    id            BIGSERIAL PRIMARY KEY,
    empresa_id    BIGINT        NOT NULL REFERENCES empresa(id) ON DELETE CASCADE,
    nome          VARCHAR(120)  NOT NULL,
    descricao     VARCHAR(1000),
    ativo         BOOLEAN       NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ   NOT NULL,
    atualizado_em TIMESTAMPTZ   NOT NULL,
    versao        BIGINT        NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uq_plano_modelo_nome_ativo ON plano_modelo(empresa_id, lower(nome)) WHERE ativo;

CREATE TABLE plano_modelo_atividade (
    id        BIGSERIAL PRIMARY KEY,
    modelo_id BIGINT        NOT NULL REFERENCES plano_modelo(id) ON DELETE CASCADE,
    ordem     INT           NOT NULL,
    titulo    VARCHAR(150)  NOT NULL,
    descricao VARCHAR(2000),
    dia_prazo INT           NOT NULL CHECK (dia_prazo >= 1)
);

CREATE INDEX idx_plano_modelo_atividade ON plano_modelo_atividade(modelo_id);

-- Atividades do plano de cada estágio.
CREATE TABLE atividade (
    id                  BIGSERIAL PRIMARY KEY,
    estagio_id          BIGINT        NOT NULL REFERENCES estagio(id) ON DELETE CASCADE,
    ordem               INT           NOT NULL,
    titulo              VARCHAR(150)  NOT NULL,
    descricao           VARCHAR(2000),
    prazo               DATE          NOT NULL,
    estado              VARCHAR(20)   NOT NULL,
    lembrete_enviado    BOOLEAN       NOT NULL DEFAULT FALSE,
    motivo_cancelamento VARCHAR(1000),
    criada_por_id       BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    criada_em           TIMESTAMPTZ   NOT NULL,
    versao              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_atividade_estado CHECK (estado IN
        ('POR_SUBMETER', 'SUBMETIDA', 'VALIDADA', 'REJEITADA', 'NAO_ENTREGUE', 'CANCELADA'))
);

CREATE INDEX idx_atividade_estagio ON atividade(estagio_id);
CREATE INDEX idx_atividade_por_submeter ON atividade(prazo) WHERE estado = 'POR_SUBMETER';

-- Entregas do estagiário: nunca alteradas por ele; a decisão do supervisor fica na própria entrega.
CREATE TABLE atividade_submissao (
    id              BIGSERIAL PRIMARY KEY,
    atividade_id    BIGINT        NOT NULL REFERENCES atividade(id) ON DELETE CASCADE,
    numero          INT           NOT NULL,
    descricao       VARCHAR(4000) NOT NULL,
    submetida_em    TIMESTAMPTZ   NOT NULL,
    decisao         VARCHAR(20),
    comentario      VARCHAR(1000),
    decidida_por_id BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    decidida_em     TIMESTAMPTZ,
    UNIQUE (atividade_id, numero),
    CONSTRAINT ck_submissao_decisao CHECK (decisao IS NULL OR decisao IN ('VALIDADA', 'REJEITADA'))
);

CREATE TABLE atividade_anexo (
    submissao_id BIGINT NOT NULL REFERENCES atividade_submissao(id) ON DELETE CASCADE,
    ficheiro_id  BIGINT NOT NULL UNIQUE REFERENCES ficheiro(id),
    PRIMARY KEY (submissao_id, ficheiro_id)
);

CREATE TABLE atividade_historico (
    id           BIGSERIAL PRIMARY KEY,
    atividade_id BIGINT        NOT NULL REFERENCES atividade(id) ON DELETE CASCADE,
    evento       VARCHAR(30)   NOT NULL,
    autor_id     BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    detalhe      VARCHAR(1000),
    criado_em    TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_atividade_historico ON atividade_historico(atividade_id);
