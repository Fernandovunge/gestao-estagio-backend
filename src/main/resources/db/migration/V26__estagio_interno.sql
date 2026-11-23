-- Estágio interno com o plano do curso (spec 2026-11-23).

-- Plano do curso: um por curso, gerido pela coordenação; copiado para o estágio interno ao criar.
CREATE TABLE plano_curso (
    id            BIGSERIAL PRIMARY KEY,
    curso_id      BIGINT      NOT NULL REFERENCES curso(id) ON DELETE CASCADE,
    criado_em     TIMESTAMPTZ NOT NULL,
    atualizado_em TIMESTAMPTZ NOT NULL,
    versao        BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_plano_curso_curso UNIQUE (curso_id)
);

CREATE TABLE plano_curso_modulo (
    id       BIGSERIAL PRIMARY KEY,
    plano_id BIGINT       NOT NULL REFERENCES plano_curso(id) ON DELETE CASCADE,
    ordem    INT          NOT NULL,
    nome     VARCHAR(120) NOT NULL,
    objetivo VARCHAR(1000),
    horas    NUMERIC(5,1) NOT NULL,
    CONSTRAINT ck_plano_curso_modulo_horas CHECK (horas > 0)
);
CREATE INDEX idx_plano_curso_modulo_plano ON plano_curso_modulo(plano_id);

CREATE TABLE plano_curso_atividade (
    id        BIGSERIAL PRIMARY KEY,
    modulo_id BIGINT       NOT NULL REFERENCES plano_curso_modulo(id) ON DELETE CASCADE,
    ordem     INT          NOT NULL,
    titulo    VARCHAR(200) NOT NULL,
    descricao VARCHAR(2000)
);
CREATE INDEX idx_plano_curso_atividade_modulo ON plano_curso_atividade(modulo_id);

-- Estágio interno: no INSUTEC, acompanhado pelo professor-orientador; nasce da coordenação (sem candidatura).
ALTER TABLE estagio
    ADD COLUMN interno BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN setor   VARCHAR(120),
    -- Âncora do recálculo em curso: o dia da última mudança de horário e as horas previstas até lá (o passado não se reescreve).
    ADD COLUMN prazos_ancora       DATE,
    ADD COLUMN prazos_horas_ancora NUMERIC(6,1),
    ADD CONSTRAINT ck_estagio_tipo CHECK (NOT (interno AND externo));
ALTER TABLE estagio DROP CONSTRAINT ck_estagio_origem;
ALTER TABLE estagio ADD CONSTRAINT ck_estagio_origem CHECK (externo OR interno OR (candidatura_id IS NOT NULL AND vaga_id IS NOT NULL));

-- Horas de cada módulo copiado (só nos internos) e prazos calculados pelas horas (deixam de o ser se mudados à mão).
ALTER TABLE atividade_fase ADD COLUMN horas NUMERIC(5,1);
ALTER TABLE atividade ADD COLUMN prazo_calculado BOOLEAN NOT NULL DEFAULT FALSE;

-- INTERNA: a empresa da própria instituição, para os estágios internos; sem conta e fora de todas as listas.
ALTER TABLE empresa DROP CONSTRAINT ck_empresa_estado_aprovacao;
ALTER TABLE empresa ADD CONSTRAINT ck_empresa_estado_aprovacao
    CHECK (estado_aprovacao IN ('PENDENTE', 'APROVADA', 'REJEITADA', 'EXTERNA', 'INTERNA'));
