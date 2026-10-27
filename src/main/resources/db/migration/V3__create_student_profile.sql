
-- Indica se o utilizador precisa de alterar a senha
-- antes de aceder às funcionalidades normais.
ALTER TABLE usuario
    ADD COLUMN alteracao_senha_obrigatoria
        BOOLEAN NOT NULL DEFAULT FALSE;

-- Perfil específico do estudante.
CREATE TABLE estudante (
                           usuario_id BIGINT PRIMARY KEY,

                           numero_estudante VARCHAR(30) NOT NULL,

                           CONSTRAINT uk_estudante_numero
                               UNIQUE (numero_estudante),

                           CONSTRAINT fk_estudante_usuario
                               FOREIGN KEY (usuario_id)
                                   REFERENCES usuario(id)
                                   ON DELETE CASCADE
);
