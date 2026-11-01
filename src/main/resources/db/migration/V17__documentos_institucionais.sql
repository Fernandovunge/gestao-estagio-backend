-- Fase 3: origem do tipo de documento (rótulo "Emitido pelo INSUTEC" para a empresa)
-- e validação configurável por tipo. Quem envia é sempre o estudante.

ALTER TABLE tipo_documento
    ADD COLUMN origem VARCHAR(20) NOT NULL DEFAULT 'ESTUDANTE',
    ADD COLUMN exige_validacao BOOLEAN NOT NULL DEFAULT TRUE,
    ADD CONSTRAINT ck_tipo_documento_origem CHECK (origem IN ('ESTUDANTE', 'INSTITUICAO'));

-- DISPENSADA: tipo sem validação; o documento conta como validado ao ser enviado.
ALTER TABLE documento_estudante
    DROP CONSTRAINT ck_documento_estudante_origem;

ALTER TABLE documento_estudante
    ADD CONSTRAINT ck_documento_estudante_origem
        CHECK (origem_validacao IN ('MANUAL', 'AUTOMATICA', 'DISPENSADA'));
