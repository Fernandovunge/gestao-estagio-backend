-- Logótipo da instituição (2026-12-29): passa a ser um só, da instituição, usado no menu, nas páginas públicas,
-- nos relatórios em PDF e na carta. O que já estava carregado na carta passa para a instituição.
ALTER TABLE instituicao ADD COLUMN logotipo_ficheiro_id BIGINT REFERENCES ficheiro(id);

UPDATE instituicao i
SET logotipo_ficheiro_id = c.logotipo_ficheiro_id
FROM carta_configuracao c
WHERE c.instituicao_id = i.id AND c.logotipo_ficheiro_id IS NOT NULL;

ALTER TABLE carta_configuracao DROP COLUMN logotipo_ficheiro_id;
