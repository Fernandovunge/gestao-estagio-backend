-- Só um CV conta na compatibilidade (2026-12-12): o serviço de IA verifica se o PDF enviado parece um CV.
-- Os CVs já enviados voltam a ser lidos e verificados: o processador de vetores recalcula o estudante e,
-- a seguir, as suas candidaturas.
ALTER TABLE estudante ADD COLUMN cv_parece_cv BOOLEAN;

UPDATE estudante SET cv_texto_ficheiro_id = NULL WHERE cv_ficheiro_id IS NOT NULL;

INSERT INTO vetor_ia (tipo, entidade_id, estado, tentativas, atualizado_em)
SELECT 'ESTUDANTE', usuario_id, 'PENDENTE', 0, now() FROM estudante WHERE cv_ficheiro_id IS NOT NULL
ON CONFLICT (tipo, entidade_id) DO UPDATE
SET estado = 'PENDENTE', tentativas = 0, proxima_tentativa_em = NULL, atualizado_em = now();
