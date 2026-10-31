-- Fase 5A: presença com entrada e saída (hora do servidor), localização,
-- horário, modalidade e local do estágio, avisos e falta.

alter table estagio
    add column modalidade        varchar(20),
    add column dias_presenciais  varchar(80),
    add column local_latitude    double precision,
    add column local_longitude   double precision,
    add column local_raio_metros int,
    add column hora_entrada      time,
    add column hora_saida        time,
    add column pausa_minutos     int,
    -- calculadas a partir do horário: podem ter meia hora (ex.: 37,5)
    alter column horas_semanais type numeric(4,1);

-- Um registo ABERTO (entrada marcada, saída ainda não) ainda não tem horas nem atividades.
alter table registo_diario
    alter column horas drop not null,
    drop constraint if exists registo_diario_horas_check,
    add constraint registo_diario_horas_check check (horas is null or horas between 0.5 and 12),
    alter column atividades drop not null,
    add column entrada_em               timestamptz,
    add column entrada_latitude         double precision,
    add column entrada_longitude        double precision,
    add column entrada_distancia_metros int,
    add column saida_em                 timestamptz,
    add column saida_latitude           double precision,
    add column saida_longitude          double precision,
    add column saida_distancia_metros   int,
    add column hora_entrada_prevista    time,
    add column hora_saida_prevista      time,
    add column pausa_minutos            int,
    add column avisos                   varchar(200),
    add column motivo_falta             varchar(1000);
