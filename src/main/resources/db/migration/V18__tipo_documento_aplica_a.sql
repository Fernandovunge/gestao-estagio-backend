-- A quem se aplica um documento obrigatório (pela fase do estágio do estudante). Os tipos existentes ficam para todos.
ALTER TABLE tipo_documento
    ADD COLUMN aplica_a VARCHAR(20) NOT NULL DEFAULT 'TODOS',
    ADD CONSTRAINT ck_tipo_documento_aplica_a CHECK (aplica_a IN ('TODOS', 'ATE_INICIO', 'SEM_ESTAGIO'));
