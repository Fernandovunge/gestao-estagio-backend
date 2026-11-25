-- Um estágio interrompido não pode impedir o estudante de recomeçar (2026-11-25).
-- A candidatura do estágio interrompido fica CONFIRMADA no histórico; por isso a regra "um só" deixa de ser
-- "uma candidatura confirmada por estudante" e passa a ser "um estágio não interrompido por estudante"
-- (vale também para os estágios externos e internos, que não têm candidatura).
DROP INDEX uk_candidatura_confirmada_estudante;

CREATE UNIQUE INDEX uk_estagio_ativo_estudante ON estagio(estudante_id) WHERE estado <> 'INTERROMPIDO';
