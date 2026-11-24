-- Histórico do ADMIN (Fase 7 B): os totais de cada mês fechado, gravados uma vez (dia 1 e ao arrancar).
-- Acessos e emails ficam NULL quando, no cálculo, o mês já começava antes da retenção dos registos detalhados.
CREATE TABLE historico_mes (
    mes                 DATE          PRIMARY KEY,
    contas_estudantes   INT           NOT NULL,
    contas_empresas     INT           NOT NULL,
    contas_outras       INT           NOT NULL,
    empresas_registadas INT           NOT NULL,
    empresas_aprovadas  INT           NOT NULL,
    dias_aprovacao_soma NUMERIC(12,2) NOT NULL,
    entradas            INT,
    falhas_login        INT,
    bloqueios           INT,
    emails_enviados     INT,
    emails_falhados     INT,
    guardado_em         TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_historico_mes_dia1 CHECK (extract(day from mes) = 1)
);
