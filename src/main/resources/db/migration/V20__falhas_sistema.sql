-- Falhas das tarefas em segundo plano, para o ADMIN (spec 2026-11-16-alertas-falhas-admin).
-- A mesma falha em aberto (tipo, chave) é uma só linha: as repetições sobem o contador.
CREATE TABLE falha_sistema (
    id               BIGSERIAL    PRIMARY KEY,
    tipo             VARCHAR(30)  NOT NULL,
    chave            VARCHAR(80)  NOT NULL,
    descricao        VARCHAR(200) NOT NULL,
    mensagem         VARCHAR(500) NOT NULL,
    ocorrencias      INT          NOT NULL DEFAULT 1,
    primeira_em      TIMESTAMPTZ  NOT NULL,
    ultima_em        TIMESTAMPTZ  NOT NULL,
    resolvida_em     TIMESTAMPTZ,
    resolvida_por_id BIGINT       REFERENCES usuario (id) ON DELETE SET NULL,
    CONSTRAINT ck_falha_tipo CHECK (tipo IN ('IA_VETOR', 'IA_LOTE', 'IA_INDISPONIVEL', 'ESTAGIO_TRANSICAO',
                                             'ATIVIDADE_PRAZO', 'EMAIL')),
    CONSTRAINT ck_falha_ocorrencias CHECK (ocorrencias >= 1)
);

CREATE UNIQUE INDEX ux_falha_aberta ON falha_sistema (tipo, chave) WHERE resolvida_em IS NULL;
CREATE INDEX ix_falha_resolvida ON falha_sistema (resolvida_em) WHERE resolvida_em IS NOT NULL;
