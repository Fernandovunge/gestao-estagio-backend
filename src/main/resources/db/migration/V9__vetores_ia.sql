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
