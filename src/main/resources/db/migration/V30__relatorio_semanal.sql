-- Relatórios, passo 2 (2026-12-04): envio semanal do relatório da empresa por email.
-- Preferência da empresa (ligado por omissão) e um só envio por empresa e semana, mesmo que o servidor reinicie.
ALTER TABLE empresa ADD COLUMN relatorio_semanal BOOLEAN NOT NULL DEFAULT TRUE;
CREATE UNIQUE INDEX uk_notificacao_relatorio_semanal ON notificacao (referencia) WHERE tipo = 'RELATORIO_SEMANAL';
-- Falha do envio semanal de uma empresa (para o ADMIN).
ALTER TABLE falha_sistema DROP CONSTRAINT ck_falha_tipo;
ALTER TABLE falha_sistema ADD CONSTRAINT ck_falha_tipo CHECK (tipo IN ('IA_VETOR', 'IA_LOTE', 'IA_INDISPONIVEL', 'ESTAGIO_TRANSICAO',
                                                                    'ATIVIDADE_PRAZO', 'EMAIL', 'RELATORIO_SEMANAL'));
