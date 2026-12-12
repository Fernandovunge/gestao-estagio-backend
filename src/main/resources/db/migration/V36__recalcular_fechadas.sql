-- As candidaturas fechadas também acompanham os dados atuais (2026-12-12): antes ficavam com o valor do momento
-- em que fecharam, e a lista da empresa (valor gravado) não batia com o painel do candidato (calculado na hora).
-- Marca-as para o RecalculoInicial as recalcular no arranque.
update candidatura
set elegivel = null
where estado not in ('SUBMETIDA', 'EM_ENTREVISTA', 'APROVADA');
