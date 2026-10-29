-- Fase 4: estágio criado a partir da candidatura confirmada, com diário,
-- dias especiais, tarefas e observações do orientador.

create table estagio (
    id              bigserial primary key,
    candidatura_id  bigint not null unique references candidatura(id),
    estudante_id    bigint not null references estudante(usuario_id),
    vaga_id         bigint not null references vaga(id),
    empresa_id      bigint not null references empresa(id),
    supervisor_id   bigint references supervisor(usuario_id),
    orientador_id   bigint references orientador(usuario_id),
    estado          varchar(30) not null,
    data_inicio     date,
    data_fim        date,
    inicio_efetivo  date,
    horas_semanais  int,
    dias_trabalho   varchar(80),
    motivo_interrupcao varchar(1000),
    confirmado_em   timestamptz not null,
    criado_em       timestamptz not null,
    atualizado_em   timestamptz not null,
    versao          bigint not null default 0
);
create index idx_estagio_estudante on estagio(estudante_id);
create index idx_estagio_empresa on estagio(empresa_id);
create index idx_estagio_supervisor on estagio(supervisor_id);
create index idx_estagio_orientador on estagio(orientador_id);
create index idx_estagio_estado on estagio(estado);

create table estagio_historico (
    id          bigserial primary key,
    estagio_id  bigint not null references estagio(id) on delete cascade,
    evento      varchar(30) not null,
    origem      varchar(30) not null,
    autor_id    bigint references usuario(id) on delete set null,
    detalhe     varchar(1000),
    criado_em   timestamptz not null
);
create index idx_estagio_historico on estagio_historico(estagio_id);

create table pedido_interrupcao (
    id                bigserial primary key,
    estagio_id        bigint not null references estagio(id) on delete cascade,
    pedido_por_id     bigint references usuario(id) on delete set null,
    origem            varchar(30) not null,
    motivo            varchar(1000) not null,
    estado            varchar(30) not null,
    resposta          varchar(1000),
    respondido_por_id bigint references usuario(id) on delete set null,
    respondido_em     timestamptz,
    criado_em         timestamptz not null
);
-- Só um pedido aberto por estágio.
create unique index ux_pedido_aberto on pedido_interrupcao(estagio_id) where estado = 'ABERTO';

create table registo_diario (
    id                   bigserial primary key,
    estagio_id           bigint not null references estagio(id) on delete cascade,
    data                 date not null,
    atividades           varchar(2000) not null,
    horas                numeric(3,1) not null check (horas between 0.5 and 12),
    estado               varchar(30) not null,
    no_prazo             boolean not null,
    comentario_devolucao varchar(1000),
    submetido_em         timestamptz not null,
    devolvido_em         timestamptz,
    validado_em          timestamptz,
    decidido_por_id      bigint references usuario(id) on delete set null,
    versao               bigint not null default 0,
    unique (estagio_id, data)
);

create table tarefa (
    id                       bigserial primary key,
    estagio_id               bigint not null references estagio(id) on delete cascade,
    titulo                   varchar(150) not null,
    descricao                varchar(2000),
    data_prevista            date not null,
    estado                   varchar(30) not null,
    concluida_em             timestamptz,
    concluida_por_id         bigint references usuario(id) on delete set null,
    conclusao_pelo_estudante boolean not null default false,
    no_prazo                 boolean,
    reaberturas              int not null default 0,
    motivo_cancelamento      varchar(1000),
    criado_por_id            bigint references usuario(id) on delete set null,
    criado_em                timestamptz not null,
    versao                   bigint not null default 0
);
create index idx_tarefa_estagio on tarefa(estagio_id);

create table tarefa_historico (
    id         bigserial primary key,
    tarefa_id  bigint not null references tarefa(id) on delete cascade,
    evento     varchar(30) not null,
    autor_id   bigint references usuario(id) on delete set null,
    detalhe    varchar(1000),
    criado_em  timestamptz not null
);
create index idx_tarefa_historico on tarefa_historico(tarefa_id);

create table registo_tarefa (
    registo_id bigint not null references registo_diario(id) on delete cascade,
    tarefa_id  bigint not null references tarefa(id) on delete cascade,
    primary key (registo_id, tarefa_id)
);

create table dia_especial (
    id            bigserial primary key,
    estagio_id    bigint not null references estagio(id) on delete cascade,
    data          date not null,
    tipo          varchar(30) not null,
    nota          varchar(500),
    criado_por_id bigint references usuario(id) on delete set null,
    criado_em     timestamptz not null,
    unique (estagio_id, data)
);

create table observacao (
    id          bigserial primary key,
    estagio_id  bigint not null references estagio(id) on delete cascade,
    registo_id  bigint references registo_diario(id) on delete cascade,
    autor_id    bigint references usuario(id) on delete set null,
    texto       varchar(2000) not null,
    criado_em   timestamptz not null,
    editado_em  timestamptz
);
create index idx_observacao_estagio on observacao(estagio_id);
