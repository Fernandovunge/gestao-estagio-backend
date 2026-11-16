-- Plano de atividades ajustado ao documento de estruturação (spec 2026-11-16-plano-atividades-ajustado).
-- Acrescenta enquadramento, objetivos, competências, fases, campos das atividades, tarefas e dois estados.
-- Nada é apagado: os planos e atividades da V19 continuam válidos (campos novos a null; sem fase = "Geral").

-- ---------- Plano Base (modelo da empresa) ----------
ALTER TABLE plano_modelo
    ADD COLUMN departamento   VARCHAR(120),
    ADD COLUMN regime         VARCHAR(200),
    ADD COLUMN objetivo_geral VARCHAR(1000);

CREATE TABLE plano_modelo_objetivo (
    modelo_id BIGINT       NOT NULL REFERENCES plano_modelo(id) ON DELETE CASCADE,
    ordem     INT          NOT NULL,
    texto     VARCHAR(300) NOT NULL,
    PRIMARY KEY (modelo_id, ordem)
);

CREATE TABLE plano_modelo_curso (
    modelo_id BIGINT NOT NULL REFERENCES plano_modelo(id) ON DELETE CASCADE,
    curso_id  BIGINT NOT NULL REFERENCES curso(id),
    PRIMARY KEY (modelo_id, curso_id)
);

CREATE TABLE plano_modelo_competencia (
    modelo_id      BIGINT NOT NULL REFERENCES plano_modelo(id) ON DELETE CASCADE,
    competencia_id BIGINT NOT NULL REFERENCES competencia(id),
    PRIMARY KEY (modelo_id, competencia_id)
);

CREATE TABLE plano_modelo_fase (
    id         BIGSERIAL PRIMARY KEY,
    modelo_id  BIGINT       NOT NULL REFERENCES plano_modelo(id) ON DELETE CASCADE,
    ordem      INT          NOT NULL,
    nome       VARCHAR(120) NOT NULL,
    finalidade VARCHAR(500)
);

CREATE INDEX idx_plano_modelo_fase ON plano_modelo_fase(modelo_id);

ALTER TABLE plano_modelo_atividade
    ADD COLUMN fase_id            BIGINT REFERENCES plano_modelo_fase(id) ON DELETE SET NULL,
    ADD COLUMN codigo             VARCHAR(10),
    ADD COLUMN objetivo           VARCHAR(500),
    ADD COLUMN orientacoes        VARCHAR(2000),
    ADD COLUMN dia_inicio         INT,
    ADD COLUMN responsavel        VARCHAR(120),
    ADD COLUMN resultado_esperado VARCHAR(500),
    ADD COLUMN criterio_conclusao VARCHAR(500),
    ADD COLUMN evidencia          VARCHAR(300),
    ADD CONSTRAINT ck_modelo_atividade_dia_inicio CHECK (dia_inicio IS NULL OR dia_inicio BETWEEN 1 AND dia_prazo);

CREATE TABLE plano_modelo_atividade_competencia (
    atividade_id   BIGINT NOT NULL REFERENCES plano_modelo_atividade(id) ON DELETE CASCADE,
    competencia_id BIGINT NOT NULL REFERENCES competencia(id),
    PRIMARY KEY (atividade_id, competencia_id)
);

UPDATE plano_modelo_atividade SET codigo = 'A' || lpad(ordem::text, 2, '0');

-- ---------- Plano Base na vaga ----------
ALTER TABLE vaga ADD COLUMN plano_modelo_id BIGINT REFERENCES plano_modelo(id) ON DELETE SET NULL;

-- ---------- Plano do estágio ----------
CREATE TABLE plano_estagio (
    estagio_id       BIGINT PRIMARY KEY REFERENCES estagio(id) ON DELETE CASCADE,
    modelo_origem_id BIGINT REFERENCES plano_modelo(id) ON DELETE SET NULL,
    departamento     VARCHAR(120),
    regime           VARCHAR(200),
    objetivo_geral   VARCHAR(1000),
    formalizado_em   TIMESTAMPTZ,
    versao           BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE plano_estagio_objetivo (
    estagio_id BIGINT       NOT NULL REFERENCES plano_estagio(estagio_id) ON DELETE CASCADE,
    ordem      INT          NOT NULL,
    texto      VARCHAR(300) NOT NULL,
    PRIMARY KEY (estagio_id, ordem)
);

CREATE TABLE plano_estagio_competencia (
    estagio_id     BIGINT NOT NULL REFERENCES plano_estagio(estagio_id) ON DELETE CASCADE,
    competencia_id BIGINT NOT NULL REFERENCES competencia(id),
    PRIMARY KEY (estagio_id, competencia_id)
);

CREATE TABLE plano_estagio_historico (
    id         BIGSERIAL PRIMARY KEY,
    estagio_id BIGINT        NOT NULL REFERENCES estagio(id) ON DELETE CASCADE,
    evento     VARCHAR(30)   NOT NULL,
    autor_id   BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    detalhe    VARCHAR(2000),
    criado_em  TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_plano_estagio_historico ON plano_estagio_historico(estagio_id);

CREATE TABLE atividade_fase (
    id         BIGSERIAL PRIMARY KEY,
    estagio_id BIGINT       NOT NULL REFERENCES estagio(id) ON DELETE CASCADE,
    ordem      INT          NOT NULL,
    nome       VARCHAR(120) NOT NULL,
    finalidade VARCHAR(500)
);

CREATE INDEX idx_atividade_fase ON atividade_fase(estagio_id);

ALTER TABLE atividade
    ADD COLUMN fase_id              BIGINT REFERENCES atividade_fase(id) ON DELETE SET NULL,
    ADD COLUMN codigo               VARCHAR(10),
    ADD COLUMN objetivo             VARCHAR(500),
    ADD COLUMN orientacoes          VARCHAR(2000),
    ADD COLUMN data_inicio_prevista DATE,
    ADD COLUMN responsavel          VARCHAR(120),
    ADD COLUMN resultado_esperado   VARCHAR(500),
    ADD COLUMN criterio_conclusao   VARCHAR(500),
    ADD COLUMN evidencia            VARCHAR(300),
    ADD COLUMN iniciada_em          TIMESTAMPTZ,
    ADD COLUMN concluida_em         TIMESTAMPTZ;

CREATE TABLE atividade_competencia (
    atividade_id   BIGINT NOT NULL REFERENCES atividade(id) ON DELETE CASCADE,
    competencia_id BIGINT NOT NULL REFERENCES competencia(id),
    PRIMARY KEY (atividade_id, competencia_id)
);

CREATE TABLE atividade_tarefa (
    id            BIGSERIAL PRIMARY KEY,
    atividade_id  BIGINT       NOT NULL REFERENCES atividade(id) ON DELETE CASCADE,
    ordem         INT          NOT NULL,
    titulo        VARCHAR(200) NOT NULL,
    feita         BOOLEAN      NOT NULL DEFAULT FALSE,
    feita_em      TIMESTAMPTZ,
    criada_por_id BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    criada_em     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_atividade_tarefa ON atividade_tarefa(atividade_id);

-- Estados: os da V19 + "Em execução" e "Em correção"; a decisão "CORRECAO" pede uma nova versão.
ALTER TABLE atividade DROP CONSTRAINT ck_atividade_estado;
ALTER TABLE atividade ADD CONSTRAINT ck_atividade_estado CHECK (estado IN
    ('POR_SUBMETER', 'EM_EXECUCAO', 'SUBMETIDA', 'EM_CORRECAO', 'VALIDADA', 'REJEITADA', 'NAO_ENTREGUE', 'CANCELADA'));
DROP INDEX idx_atividade_por_submeter;
CREATE INDEX idx_atividade_aberta ON atividade(prazo) WHERE estado IN ('POR_SUBMETER', 'EM_EXECUCAO', 'EM_CORRECAO');

ALTER TABLE atividade_submissao DROP CONSTRAINT ck_submissao_decisao;
ALTER TABLE atividade_submissao ADD CONSTRAINT ck_submissao_decisao
    CHECK (decisao IS NULL OR decisao IN ('VALIDADA', 'REJEITADA', 'CORRECAO'));

-- Dados existentes: códigos pela ordem; um plano por estágio; os que já começaram ficam formalizados no início.
UPDATE atividade SET codigo = 'A' || lpad(ordem::text, 2, '0');
UPDATE atividade a SET concluida_em = s.decidida_em
FROM atividade_submissao s
WHERE s.atividade_id = a.id AND a.estado = 'VALIDADA' AND s.decisao = 'VALIDADA';
INSERT INTO plano_estagio (estagio_id, formalizado_em)
SELECT id, CASE WHEN estado <> 'EM_PREPARACAO' AND data_inicio IS NOT NULL THEN data_inicio::timestamptz END
FROM estagio;
