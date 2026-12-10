-- Compatibilidade mais realista (2026-12-10): o que falta conta 0, sem repartir os pesos, e a semelhança só conta
-- com texto do próprio estudante. Marca as candidaturas ativas para o RecalculoInicial as recalcular no arranque.
update candidatura
set elegivel = null
where estado in ('SUBMETIDA', 'EM_ENTREVISTA', 'APROVADA');
