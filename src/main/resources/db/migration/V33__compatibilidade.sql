-- Compatibilidade segundo a monografia (spec 2026-12-10): requisitos obrigatórios da vaga (elegibilidade),
-- áreas de interesse do estudante (critério CC04), marca de elegibilidade na candidatura e vetor INTERESSES.

ALTER TABLE vaga
    ADD COLUMN so_cursos_indicados BOOLEAN  NOT NULL DEFAULT FALSE,
    ADD COLUMN ano_minimo          SMALLINT,
    ADD COLUMN modalidade_exigida  BOOLEAN  NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_vaga_ano_minimo CHECK (ano_minimo BETWEEN 1 AND 5);

CREATE TABLE area_interesse (
    id   BIGSERIAL PRIMARY KEY,
    nome VARCHAR(120) NOT NULL UNIQUE
);

INSERT INTO area_interesse (nome) VALUES
    ('Informática e Sistemas de Informação'),
    ('Redes e Telecomunicações'),
    ('Engenharia Civil'),
    ('Gestão e Administração'),
    ('Contabilidade e Finanças'),
    ('Direito'),
    ('Economia'),
    ('Recursos Humanos'),
    ('Marketing e Comunicação'),
    ('Arquitetura');

CREATE TABLE estudante_area_interesse (
    estudante_id      BIGINT NOT NULL REFERENCES estudante (usuario_id) ON DELETE CASCADE,
    area_interesse_id BIGINT NOT NULL REFERENCES area_interesse (id),
    PRIMARY KEY (estudante_id, area_interesse_id)
);

-- null = ainda não calculada no modelo novo (o recálculo inicial preenche).
ALTER TABLE candidatura ADD COLUMN elegivel BOOLEAN;

ALTER TABLE vetor_ia DROP CONSTRAINT ck_vetor_ia_tipo;
ALTER TABLE vetor_ia ADD CONSTRAINT ck_vetor_ia_tipo CHECK (tipo IN ('ESTUDANTE', 'VAGA', 'VAGA_AREA', 'CURSO', 'INTERESSES'));
