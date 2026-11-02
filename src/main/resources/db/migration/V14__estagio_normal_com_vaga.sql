-- Um estágio normal tem sempre candidatura e vaga; só o externo (empresa fora do sistema) dispensa as duas.
ALTER TABLE estagio DROP CONSTRAINT ck_estagio_origem;
ALTER TABLE estagio
    ADD CONSTRAINT ck_estagio_origem CHECK (externo OR (candidatura_id IS NOT NULL AND vaga_id IS NOT NULL));
