-- Dia em que o estágio foi interrompido: os indicadores param aí
-- (sem isto, os dias depois da interrupção contavam como faltas).
alter table estagio add column interrompido_em date;

update estagio e set interrompido_em = (
    select (max(h.criado_em) at time zone 'Africa/Luanda')::date
    from estagio_historico h
    where h.estagio_id = e.id and h.evento = 'INTERROMPIDO')
where e.estado = 'INTERROMPIDO';
