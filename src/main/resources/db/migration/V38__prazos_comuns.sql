-- Percurso dos estudantes (spec 2026-12-21): o calendário do ano letivo fica só com os prazos comuns a todos.
-- A Preparação, os Estágios e os Relatórios e avaliação acontecem em datas diferentes para cada estudante (cada
-- empresa marca as suas), por isso deixam de ser etapas do ano letivo. As datas dessas etapas são apagadas.
DELETE FROM etapa_ano_letivo WHERE tipo IN ('PREPARACAO', 'ESTAGIOS', 'RELATORIOS_AVALIACAO');
ALTER TABLE etapa_ano_letivo DROP CONSTRAINT ck_etapa_ano_letivo_tipo;
ALTER TABLE etapa_ano_letivo ADD CONSTRAINT ck_etapa_ano_letivo_tipo CHECK (tipo IN ('REGISTO_DOCUMENTACAO', 'CANDIDATURAS'));

-- Opcional: até quando as notas finais do ano têm de estar fechadas (para a pauta).
ALTER TABLE ano_letivo ADD COLUMN notas_fechadas_ate DATE;
ALTER TABLE ano_letivo ADD CONSTRAINT ck_ano_letivo_notas_fechadas
    CHECK (notas_fechadas_ate IS NULL OR notas_fechadas_ate BETWEEN inicio AND fim);
