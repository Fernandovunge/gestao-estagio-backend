-- Estágio (nasce da candidatura confirmada): horário, local e presença, diário, dias especiais,
-- tarefas, observações do orientador e pedidos de interrupção.

CREATE TABLE estagio (
    id                 BIGSERIAL PRIMARY KEY,
    candidatura_id     BIGINT      NOT NULL UNIQUE REFERENCES candidatura(id),
    estudante_id       BIGINT      NOT NULL REFERENCES estudante(usuario_id),
    vaga_id            BIGINT      NOT NULL REFERENCES vaga(id),
    empresa_id         BIGINT      NOT NULL REFERENCES empresa(id),
    supervisor_id      BIGINT REFERENCES supervisor(usuario_id),
    orientador_id      BIGINT REFERENCES orientador(usuario_id),
    estado             VARCHAR(30) NOT NULL,
    data_inicio        DATE,
    data_fim           DATE,
    inicio_efetivo     DATE,
    -- Calculadas a partir do horário: podem ter meia hora (ex.: 37,5).
    horas_semanais     NUMERIC(4, 1),
    dias_trabalho      VARCHAR(80),
    modalidade         VARCHAR(20),
    dias_presenciais   VARCHAR(80),
    local_latitude     DOUBLE PRECISION,
    local_longitude    DOUBLE PRECISION,
    local_raio_metros  INT,
    hora_entrada       TIME,
    hora_saida         TIME,
    pausa_minutos      INT,
    motivo_interrupcao VARCHAR(1000),
    -- Dia da interrupção: os indicadores param aí.
    interrompido_em    DATE,
    confirmado_em      TIMESTAMPTZ NOT NULL,
    criado_em          TIMESTAMPTZ NOT NULL,
    atualizado_em      TIMESTAMPTZ NOT NULL,
    versao             BIGINT      NOT NULL DEFAULT 0
);

CREATE INDEX idx_estagio_estudante ON estagio(estudante_id);
CREATE INDEX idx_estagio_empresa ON estagio(empresa_id);
CREATE INDEX idx_estagio_supervisor ON estagio(supervisor_id);
CREATE INDEX idx_estagio_orientador ON estagio(orientador_id);
CREATE INDEX idx_estagio_estado ON estagio(estado);

CREATE TABLE estagio_historico (
    id         BIGSERIAL PRIMARY KEY,
    estagio_id BIGINT       NOT NULL REFERENCES estagio(id) ON DELETE CASCADE,
    evento     VARCHAR(30)  NOT NULL,
    origem     VARCHAR(30)  NOT NULL,
    autor_id   BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    detalhe    VARCHAR(1000),
    criado_em  TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_estagio_historico ON estagio_historico(estagio_id);

CREATE TABLE pedido_interrupcao (
    id                BIGSERIAL PRIMARY KEY,
    estagio_id        BIGINT        NOT NULL REFERENCES estagio(id) ON DELETE CASCADE,
    pedido_por_id     BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    origem            VARCHAR(30)   NOT NULL,
    motivo            VARCHAR(1000) NOT NULL,
    estado            VARCHAR(30)   NOT NULL,
    resposta          VARCHAR(1000),
    respondido_por_id BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    respondido_em     TIMESTAMPTZ,
    criado_em         TIMESTAMPTZ   NOT NULL
);

-- Só um pedido aberto por estágio.
CREATE UNIQUE INDEX ux_pedido_aberto ON pedido_interrupcao(estagio_id) WHERE estado = 'ABERTO';

-- Um registo por dia. Um registo ABERTO (entrada marcada, saída ainda não) ainda não tem horas nem atividades.
CREATE TABLE registo_diario (
    id                       BIGSERIAL PRIMARY KEY,
    estagio_id               BIGINT       NOT NULL REFERENCES estagio(id) ON DELETE CASCADE,
    data                     DATE         NOT NULL,
    atividades               VARCHAR(2000),
    horas                    NUMERIC(3, 1),
    estado                   VARCHAR(30)  NOT NULL,
    no_prazo                 BOOLEAN      NOT NULL,
    comentario_devolucao     VARCHAR(1000),
    submetido_em             TIMESTAMPTZ  NOT NULL,
    devolvido_em             TIMESTAMPTZ,
    validado_em              TIMESTAMPTZ,
    decidido_por_id          BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    -- Presença: hora do servidor e localização da entrada e da saída.
    entrada_em               TIMESTAMPTZ,
    entrada_latitude         DOUBLE PRECISION,
    entrada_longitude        DOUBLE PRECISION,
    entrada_distancia_metros INT,
    saida_em                 TIMESTAMPTZ,
    saida_latitude           DOUBLE PRECISION,
    saida_longitude          DOUBLE PRECISION,
    saida_distancia_metros   INT,
    -- Horário previsto nesse dia (copiado do estágio).
    hora_entrada_prevista    TIME,
    hora_saida_prevista      TIME,
    pausa_minutos            INT,
    avisos                   VARCHAR(200),
    motivo_falta             VARCHAR(1000),
    versao                   BIGINT       NOT NULL DEFAULT 0,

    UNIQUE (estagio_id, data),
    CONSTRAINT registo_diario_horas_check CHECK (horas IS NULL OR horas BETWEEN 0.5 AND 12)
);

CREATE TABLE tarefa (
    id                       BIGSERIAL PRIMARY KEY,
    estagio_id               BIGINT       NOT NULL REFERENCES estagio(id) ON DELETE CASCADE,
    titulo                   VARCHAR(150) NOT NULL,
    descricao                VARCHAR(2000),
    data_prevista            DATE         NOT NULL,
    estado                   VARCHAR(30)  NOT NULL,
    concluida_em             TIMESTAMPTZ,
    concluida_por_id         BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    conclusao_pelo_estudante BOOLEAN      NOT NULL DEFAULT FALSE,
    no_prazo                 BOOLEAN,
    reaberturas              INT          NOT NULL DEFAULT 0,
    motivo_cancelamento      VARCHAR(1000),
    criado_por_id            BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    criado_em                TIMESTAMPTZ  NOT NULL,
    versao                   BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX idx_tarefa_estagio ON tarefa(estagio_id);

CREATE TABLE tarefa_historico (
    id        BIGSERIAL PRIMARY KEY,
    tarefa_id BIGINT        NOT NULL REFERENCES tarefa(id) ON DELETE CASCADE,
    evento    VARCHAR(30)   NOT NULL,
    autor_id  BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    detalhe   VARCHAR(1000),
    criado_em TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_tarefa_historico ON tarefa_historico(tarefa_id);

CREATE TABLE registo_tarefa (
    registo_id BIGINT NOT NULL REFERENCES registo_diario(id) ON DELETE CASCADE,
    tarefa_id  BIGINT NOT NULL REFERENCES tarefa(id) ON DELETE CASCADE,
    PRIMARY KEY (registo_id, tarefa_id)
);

CREATE TABLE dia_especial (
    id            BIGSERIAL PRIMARY KEY,
    estagio_id    BIGINT      NOT NULL REFERENCES estagio(id) ON DELETE CASCADE,
    data          DATE        NOT NULL,
    tipo          VARCHAR(30) NOT NULL,
    nota          VARCHAR(500),
    criado_por_id BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    criado_em     TIMESTAMPTZ NOT NULL,
    UNIQUE (estagio_id, data)
);

CREATE TABLE observacao (
    id         BIGSERIAL PRIMARY KEY,
    estagio_id BIGINT        NOT NULL REFERENCES estagio(id) ON DELETE CASCADE,
    registo_id BIGINT REFERENCES registo_diario(id) ON DELETE CASCADE,
    autor_id   BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    texto      VARCHAR(2000) NOT NULL,
    criado_em  TIMESTAMPTZ   NOT NULL,
    editado_em TIMESTAMPTZ
);

CREATE INDEX idx_observacao_estagio ON observacao(estagio_id);
