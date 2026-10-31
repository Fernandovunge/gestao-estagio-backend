-- Fase 5B: avaliação do estágio segundo o regulamento do INSUTEC
-- (ficha oficial da empresa + relatório final classificado pelo orientador).

alter table empresa
    add column tipo       varchar(20),
    add column localidade varchar(120);

create table avaliacao (
    id               bigserial primary key,
    estagio_id       bigint not null unique references estagio(id) on delete cascade,
    estado           varchar(20) not null,
    nota_final       numeric(4,1),
    resultado        varchar(20),
    motivo_resultado varchar(300),
    sem_ficha        boolean not null default false,
    parecer          varchar(4000),
    horas_validadas  numeric(6,1),
    fechada_em       timestamptz,
    fechada_por_id   bigint references usuario(id) on delete set null,
    criada_em        timestamptz not null,
    versao           bigint not null default 0
);

create table ficha_empresa (
    id                    bigserial primary key,
    avaliacao_id          bigint not null unique references avaliacao(id) on delete cascade,
    desempenho            int check (desempenho between 1 and 5),
    rigor_iniciativa      int check (rigor_iniciativa between 1 and 5),
    dominio_tecnico       int check (dominio_tecnico between 1 and 5),
    trabalho_equipa       int check (trabalho_equipa between 1 and 5),
    assiduidade           int check (assiduidade between 1 and 5),
    pontualidade          int check (pontualidade between 1 and 5),
    relacoes_humanas      int check (relacoes_humanas between 1 and 5),
    responsabilidade      int check (responsabilidade between 1 and 5),
    sugestao_assiduidade  int,
    sugestao_pontualidade int,
    comentario            varchar(2000),
    resultado             numeric(2,1),
    horas_total           numeric(6,1),
    submetida_em          timestamptz,
    fora_do_prazo         boolean not null default false,
    supervisor_id         bigint references usuario(id) on delete set null,
    atualizada_em         timestamptz not null
);

create table relatorio_estagio (
    id                    bigserial primary key,
    avaliacao_id          bigint not null references avaliacao(id) on delete cascade,
    tipo                  varchar(20) not null,
    ficheiro_id           bigint not null references ficheiro(id),
    entregue_em           timestamptz not null,
    no_prazo              boolean not null,
    comentario_orientador varchar(2000),
    comentado_em          timestamptz,
    unique (avaliacao_id, tipo)
);

create table classificacao_criterio (
    id           bigserial primary key,
    avaliacao_id bigint not null references avaliacao(id) on delete cascade,
    criterio     varchar(1) not null,
    nota         numeric(3,1) not null check (nota between 0 and 20),
    comentario   varchar(1000),
    unique (avaliacao_id, criterio)
);

create table avaliacao_historico (
    id           bigserial primary key,
    avaliacao_id bigint not null references avaliacao(id) on delete cascade,
    evento       varchar(30) not null,
    autor_id     bigint references usuario(id) on delete set null,
    detalhe      varchar(1000),
    criado_em    timestamptz not null
);
create index idx_avaliacao_historico on avaliacao_historico(avaliacao_id);

-- Estágios já iniciados recebem a sua avaliação (a partir de agora nasce no início do estágio).
insert into avaliacao (estagio_id, estado, criada_em)
select id, 'EM_CURSO', now() from estagio where estado in ('EM_CURSO', 'CONCLUIDO');
