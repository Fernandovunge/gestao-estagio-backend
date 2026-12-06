-- Carta de estágio digital (spec 2026-12-06): coordenadores de curso, configuração da carta e pedidos.

INSERT INTO papel (nome, descricao) VALUES
    ('COORDENADOR_CURSO', 'Coordenador de curso: assina as cartas de estágio e consulta os estudantes dos seus cursos');

CREATE TABLE coordenador_curso (
    usuario_id             BIGINT PRIMARY KEY REFERENCES usuario(id) ON DELETE CASCADE,
    titulo                 VARCHAR(30),
    cargo                  VARCHAR(150) NOT NULL,
    assinatura_ficheiro_id BIGINT REFERENCES ficheiro(id)
);

-- Um coordenador pode ter vários cursos; um curso tem no máximo um coordenador ATIVO (regra no serviço).
CREATE TABLE coordenador_curso_curso (
    coordenador_id BIGINT NOT NULL REFERENCES coordenador_curso(usuario_id) ON DELETE CASCADE,
    curso_id       BIGINT NOT NULL REFERENCES curso(id),
    PRIMARY KEY (coordenador_id, curso_id)
);
CREATE INDEX ix_coordenador_curso_curso ON coordenador_curso_curso (curso_id);

CREATE TABLE carta_configuracao (
    instituicao_id      BIGINT PRIMARY KEY REFERENCES instituicao(id),
    texto               TEXT,
    carimbo_ficheiro_id BIGINT REFERENCES ficheiro(id),
    logotipo_ficheiro_id BIGINT REFERENCES ficheiro(id),
    atualizado_em       TIMESTAMPTZ NOT NULL,
    atualizado_por_id   BIGINT REFERENCES usuario(id) ON DELETE SET NULL
);

CREATE TABLE pedido_carta (
    id                 BIGSERIAL PRIMARY KEY,
    estudante_id       BIGINT       NOT NULL REFERENCES estudante(usuario_id) ON DELETE CASCADE,
    entidade           VARCHAR(150) NOT NULL,
    -- O nome da entidade sem acentos nem maiúsculas: um só pedido ativo por entidade.
    entidade_chave     VARCHAR(150) NOT NULL,
    destinatario       VARCHAR(200) NOT NULL,
    nota               VARCHAR(500),
    estado             VARCHAR(20)  NOT NULL,
    orientador_id      BIGINT REFERENCES orientador(usuario_id),
    motivo             VARCHAR(500),
    triado_por_id      BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    triado_em          TIMESTAMPTZ,
    assinado_por_id    BIGINT REFERENCES coordenador_curso(usuario_id),
    assinado_em        TIMESTAMPTZ,
    -- Cópias no momento da emissão (o perfil pode mudar depois; a carta não).
    estudante_nome     VARCHAR(150),
    curso_nome         VARCHAR(150),
    signatario_titulo  VARCHAR(30),
    signatario_nome    VARCHAR(150),
    signatario_cargo   VARCHAR(150),
    numero             VARCHAR(20) UNIQUE,
    codigo             VARCHAR(14) UNIQUE,
    pdf_ficheiro_id    BIGINT REFERENCES ficheiro(id),
    ano_letivo_id      BIGINT REFERENCES ano_letivo(id),
    valida_ate         DATE,
    anulado_por_id     BIGINT REFERENCES usuario(id) ON DELETE SET NULL,
    anulado_em         TIMESTAMPTZ,
    criado_em          TIMESTAMPTZ  NOT NULL,
    atualizado_em      TIMESTAMPTZ  NOT NULL,
    versao             BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_pedido_carta_estado CHECK (estado IN
        ('PEDIDA', 'PARA_ASSINATURA', 'EMITIDA', 'RECUSADA', 'CANCELADA', 'ANULADA'))
);
CREATE INDEX ix_pedido_carta_estudante ON pedido_carta (estudante_id, estado);
CREATE INDEX ix_pedido_carta_estado ON pedido_carta (estado, criado_em);

-- O último número emitido em cada ano (CE-<ano>-<0001>).
CREATE TABLE carta_numeracao (
    ano    INT PRIMARY KEY,
    ultimo INT NOT NULL
);
