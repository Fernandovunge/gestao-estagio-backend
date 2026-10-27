-- Fase 3: compatibilidade estudante ↔ vaga e recomendações.

-- Competências pedidas pela vaga (obrigatórias ou desejáveis, com nível mínimo).
CREATE TABLE vaga_competencia (
    vaga_id        BIGINT   NOT NULL REFERENCES vaga(id) ON DELETE CASCADE,
    competencia_id BIGINT   NOT NULL REFERENCES competencia(id),
    obrigatoria    BOOLEAN  NOT NULL,
    nivel_minimo   SMALLINT NOT NULL CHECK (nivel_minimo BETWEEN 1 AND 5),
    PRIMARY KEY (vaga_id, competencia_id)
);

-- Cursos a que a vaga se destina (opcional).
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

-- Vetores calculados pelo serviço de IA (um por estudante, vaga, área da vaga e curso).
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
    PRIMARY KEY (tipo, entidade_id),
    CONSTRAINT ck_vetor_ia_tipo CHECK (tipo IN ('ESTUDANTE', 'VAGA', 'VAGA_AREA', 'CURSO')),
    CONSTRAINT ck_vetor_ia_estado CHECK (estado IN ('PENDENTE', 'ATUALIZADO', 'SEM_TEXTO', 'ERRO'))
);

CREATE INDEX idx_vetor_ia_pendentes ON vetor_ia (estado, proxima_tentativa_em);
CREATE INDEX idx_vetor_ia_vagas ON vetor_ia USING hnsw (vetor vector_cosine_ops) WHERE tipo = 'VAGA';
