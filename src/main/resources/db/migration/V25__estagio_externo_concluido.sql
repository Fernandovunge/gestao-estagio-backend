-- Estágio externo já concluído (spec 2026-11-21): o estudante regista um estágio que já terminou, com as horas
-- totais e o relatório final; a aprovação cria o estágio já CONCLUIDO, sem acompanhamento.

ALTER TABLE pedido_estagio_externo
    ADD COLUMN concluido             BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN horas_totais          NUMERIC(6, 1),
    ADD COLUMN relatorio_ficheiro_id BIGINT REFERENCES ficheiro(id),
    ALTER COLUMN modalidade    DROP NOT NULL,
    ALTER COLUMN dias_trabalho DROP NOT NULL,
    ALTER COLUMN hora_entrada  DROP NOT NULL,
    ALTER COLUMN hora_saida    DROP NOT NULL,
    ALTER COLUMN pausa_minutos DROP NOT NULL;

-- Um pedido "a começar" tem horário; um concluído tem horas e relatório.
ALTER TABLE pedido_estagio_externo ADD CONSTRAINT ck_pedido_externo_concluido CHECK (
    (NOT concluido AND modalidade IS NOT NULL AND dias_trabalho IS NOT NULL AND hora_entrada IS NOT NULL
         AND hora_saida IS NOT NULL AND pausa_minutos IS NOT NULL)
    OR (concluido AND horas_totais IS NOT NULL AND relatorio_ficheiro_id IS NOT NULL));

ALTER TABLE estagio
    ADD COLUMN sem_acompanhamento BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN horas_declaradas   NUMERIC(6, 1);

-- O orientador pode devolver o relatório de um estágio concluído (ficha em falta ou ilegível).
ALTER TABLE relatorio_estagio
    ADD COLUMN devolvido_em     TIMESTAMPTZ,
    ADD COLUMN motivo_devolucao VARCHAR(500);
