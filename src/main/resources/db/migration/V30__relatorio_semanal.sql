-- Relatórios, passo 2 (2026-12-04): envio semanal do relatório da empresa por email.
-- Preferência da empresa (ligado por omissão) e um só envio por empresa e semana, mesmo que o servidor reinicie.
ALTER TABLE empresa ADD COLUMN relatorio_semanal BOOLEAN NOT NULL DEFAULT TRUE;
CREATE UNIQUE INDEX uk_notificacao_relatorio_semanal ON notificacao (referencia) WHERE tipo = 'RELATORIO_SEMANAL';
