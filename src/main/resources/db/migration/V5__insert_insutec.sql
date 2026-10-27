INSERT INTO instituicao (
    nome,
    sigla,
    conta_ativa,
    criado_em,
    atualizado_em
)
SELECT
    'Instituto Superior Politécnico de Ciências e Tecnologias',
    'INSUTEC',
    TRUE,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
    WHERE NOT EXISTS (
    SELECT 1
    FROM instituicao
    WHERE UPPER(sigla) = 'INSUTEC'
       OR UPPER(nome) =
          UPPER('Instituto Superior Politécnico de Ciências e Tecnologias')
);