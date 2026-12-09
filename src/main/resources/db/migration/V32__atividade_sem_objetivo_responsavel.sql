-- Decisão de 2026-12-09: menos campos por atividade.
-- O objetivo de cada atividade só se via quando preenchido e o «O que deve ficar feito» já diz o mesmo: sai.
-- O responsável sai do Plano Base (um modelo não sabe quem vai acompanhar), mas fica na atividade do estágio,
-- onde o supervisor o define em «Ajustar» e o estagiário o vê.
ALTER TABLE plano_modelo_atividade DROP COLUMN objetivo, DROP COLUMN responsavel;
ALTER TABLE atividade DROP COLUMN objetivo;
