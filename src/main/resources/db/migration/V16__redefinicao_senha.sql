-- Links de redefinição de senha (o ADMIN repõe a senha de outro ADMIN). Só o hash do token fica guardado.
CREATE TABLE redefinicao_senha (
    id            BIGSERIAL PRIMARY KEY,
    usuario_id    BIGINT      NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    token_hash    VARCHAR(64) NOT NULL,
    criado_por_id BIGINT      REFERENCES usuario (id) ON DELETE SET NULL,
    criado_em     TIMESTAMPTZ NOT NULL,
    expira_em     TIMESTAMPTZ NOT NULL,
    usado_em      TIMESTAMPTZ,
    anulado_em    TIMESTAMPTZ,
    CONSTRAINT uk_redefinicao_senha_token UNIQUE (token_hash)
);

CREATE INDEX ix_redefinicao_senha_usuario ON redefinicao_senha (usuario_id);
