-- Relatórios (spec 2026-12-04): a data em que a vaga foi encerrada, para o movimento "Vagas publicadas / encerradas".
ALTER TABLE vaga ADD COLUMN encerrada_em TIMESTAMPTZ;
UPDATE vaga SET encerrada_em = atualizado_em WHERE estado = 'ENCERRADA';
