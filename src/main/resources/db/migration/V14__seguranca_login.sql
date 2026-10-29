-- Segurança do login: contador de falhas por identificador e registo de acessos.

-- Uma linha por identificador escrito (email ou nº de estudante, em minúsculas),
-- exista ou não a conta.
create table tentativa_login (
    identificador varchar(254) primary key,
    falhas        int not null default 0,
    ultima_falha  timestamptz not null,
    bloqueado_ate timestamptz
);

create table registo_acesso (
    id            bigserial primary key,
    usuario_id    bigint references usuario(id) on delete set null,
    identificador varchar(254),
    evento        varchar(40) not null,
    ip            varchar(45),
    user_agent    varchar(300),
    criado_em     timestamptz not null
);

create index idx_registo_acesso_criado on registo_acesso(criado_em desc);
create index idx_registo_acesso_usuario on registo_acesso(usuario_id);
