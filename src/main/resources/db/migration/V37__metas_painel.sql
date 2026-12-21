-- Painel da coordenação (spec 2026-12-21): meta de colocação do ano letivo e limite de estagiários por orientador.
ALTER TABLE ano_letivo ADD COLUMN meta_colocacao INTEGER CHECK (meta_colocacao BETWEEN 1 AND 100);
ALTER TABLE ano_letivo ADD COLUMN meta_colocacao_data DATE;
ALTER TABLE instituicao ADD COLUMN limite_estagiarios_orientador INTEGER CHECK (limite_estagiarios_orientador BETWEEN 1 AND 99);
