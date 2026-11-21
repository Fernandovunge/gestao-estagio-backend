-- Edição de dados e atributos novos (spec 2026-11-21).

-- Telefone de todas as contas. 30 caracteres: os telefones antigos do supervisor passam tal como estavam
-- quando não encaixam na regra de Angola (a regra só se aplica ao gravar; nenhum dado se perde).
ALTER TABLE usuario ADD COLUMN telefone VARCHAR(30);

UPDATE usuario u
SET telefone = CASE
        WHEN s.d ~ '^[29][0-9]{8}$' THEN '+244 ' || substr(s.d, 1, 3) || ' ' || substr(s.d, 4, 3) || ' ' || substr(s.d, 7, 3)
        ELSE s.original
    END
FROM (SELECT usuario_id,
             btrim(telefone) AS original,
             regexp_replace(regexp_replace(telefone, '\s', '', 'g'), '^\+244', '') AS d
      FROM supervisor
      WHERE telefone IS NOT NULL AND btrim(telefone) <> '') s
WHERE u.id = s.usuario_id;

ALTER TABLE supervisor DROP COLUMN telefone;
ALTER TABLE supervisor ADD COLUMN departamento VARCHAR(100);
ALTER TABLE supervisor ADD COLUMN formacao VARCHAR(150);

ALTER TABLE orientador ADD COLUMN area_especialidade VARCHAR(150);

ALTER TABLE estudante ADD COLUMN numero_bi VARCHAR(14);
ALTER TABLE estudante ADD COLUMN emergencia_nome VARCHAR(150);
ALTER TABLE estudante ADD COLUMN emergencia_parentesco VARCHAR(50);
ALTER TABLE estudante ADD COLUMN emergencia_telefone VARCHAR(30);
ALTER TABLE estudante ADD COLUMN turma VARCHAR(30);
ALTER TABLE estudante ADD COLUMN turno VARCHAR(15);
ALTER TABLE estudante ADD CONSTRAINT ck_estudante_turno CHECK (turno IN ('DIURNO', 'POS_LABORAL'));
CREATE UNIQUE INDEX ux_estudante_numero_bi ON estudante (numero_bi) WHERE numero_bi IS NOT NULL;

ALTER TABLE empresa ADD COLUMN representante_nome VARCHAR(150);
ALTER TABLE empresa ADD COLUMN representante_cargo VARCHAR(100);
ALTER TABLE empresa ADD COLUMN website VARCHAR(255);

-- Pedidos de mudança do email de entrada, confirmados por link enviado ao email novo. Só o hash do token.
CREATE TABLE alteracao_email (
    id             BIGSERIAL PRIMARY KEY,
    usuario_id     BIGINT       NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    email_novo     VARCHAR(254) NOT NULL,
    token_hash     VARCHAR(64)  NOT NULL,
    pedido_por_id  BIGINT       REFERENCES usuario (id) ON DELETE SET NULL,
    criado_em      TIMESTAMPTZ  NOT NULL,
    expira_em      TIMESTAMPTZ  NOT NULL,
    confirmado_em  TIMESTAMPTZ,
    anulado_em     TIMESTAMPTZ,
    CONSTRAINT uk_alteracao_email_token UNIQUE (token_hash)
);

CREATE INDEX ix_alteracao_email_usuario ON alteracao_email (usuario_id);
