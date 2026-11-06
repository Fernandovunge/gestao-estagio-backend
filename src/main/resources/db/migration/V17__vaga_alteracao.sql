-- Histórico das alterações de vagas publicadas (Fase 4 C): uma linha por campo alterado.
CREATE TABLE vaga_alteracao (
    id           BIGSERIAL PRIMARY KEY,
    vaga_id      BIGINT      NOT NULL REFERENCES vaga (id) ON DELETE CASCADE,
    alterado_por BIGINT      NOT NULL REFERENCES usuario (id),
    alterado_em  TIMESTAMPTZ NOT NULL,
    campo        VARCHAR(40) NOT NULL,
    antes        TEXT,
    depois       TEXT
);

CREATE INDEX ix_vaga_alteracao_vaga ON vaga_alteracao (vaga_id, alterado_em DESC);
