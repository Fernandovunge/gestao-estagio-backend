-- Spec 2026-11-20: antes de o estágio começar, o plano é interno da empresa e o estagiário não é avisado das
-- alterações. Os avisos PLANO_ALTERADO enviados nessa altura (antes desta regra) saem das caixas dos estudantes.
-- "Ainda não começou" = em preparação, ou interrompido sem início efetivo (o mesmo que AcessoEstagio.antesDoInicio).
DELETE FROM notificacao n
USING estagio e
WHERE n.tipo = 'PLANO_ALTERADO'
  AND n.referencia = 'plano:' || e.id
  AND (e.estado = 'EM_PREPARACAO' OR (e.estado = 'INTERROMPIDO' AND e.inicio_efetivo IS NULL));
