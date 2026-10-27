-- Controlo de concorrência otimista: impede que um reenvio do estudante e
-- uma validação da coordenação, feitos ao mesmo tempo, se sobreponham.
ALTER TABLE documento_estudante
    ADD COLUMN versao BIGINT NOT NULL DEFAULT 0;
