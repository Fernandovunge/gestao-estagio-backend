-- As contas de empresa passam a usar alteracao_senha_obrigatoria = true
-- enquanto a empresa não define a senha pelo convite. Assim, reativar uma
-- empresa só reativa a conta de quem já tinha definido a senha.
--
-- Contas criadas antes desta regra: as que ainda têm convite por usar
-- nunca foram ativadas.
UPDATE usuario u
SET alteracao_senha_obrigatoria = TRUE
WHERE u.conta_ativa = FALSE
  AND EXISTS (
      SELECT 1
      FROM empresa e
      JOIN convites_empresas c ON c.empresa_id = e.id
      WHERE e.usuario_responsavel_id = u.id
  );
