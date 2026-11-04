-- Fase 6: avisos de cada utilizador (sino da aplicação) e a fila dos emails dos avisos importantes.
CREATE TABLE notificacao (
    id                      BIGSERIAL PRIMARY KEY,
    destinatario_id         BIGINT       NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    tipo                    VARCHAR(50)  NOT NULL,
    titulo                  VARCHAR(150) NOT NULL,
    mensagem                VARCHAR(500) NOT NULL,
    link                    VARCHAR(300),
    referencia              VARCHAR(60),
    lida_em                 TIMESTAMPTZ,
    criada_em               TIMESTAMPTZ  NOT NULL,
    email_estado            VARCHAR(20)  NOT NULL DEFAULT 'NAO_APLICAVEL',
    email_tentativas        SMALLINT     NOT NULL DEFAULT 0,
    email_proxima_tentativa TIMESTAMPTZ,
    CONSTRAINT ck_notificacao_email_estado
        CHECK (email_estado IN ('NAO_APLICAVEL', 'PENDENTE', 'ENVIADO', 'FALHOU'))
);

CREATE INDEX ix_notificacao_destinatario ON notificacao (destinatario_id, lida_em, criada_em DESC);
CREATE INDEX ix_notificacao_fila ON notificacao (email_proxima_tentativa) WHERE email_estado = 'PENDENTE';
CREATE INDEX ix_notificacao_referencia ON notificacao (destinatario_id, tipo, referencia) WHERE referencia IS NOT NULL;
