package com.insutec.gestao_estagios.estagios;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;

/**
 * Dados reais (por SQL) para os testes de integração do plano de atividades: uma empresa com supervisor,
 * um orientador, um estudante com um estágio normal e outro estudante com um estágio externo.
 */
public final class DadosPlano {

    private final JdbcTemplate jdbc;
    private int seq;

    public long empresaUsuario;
    public long empresaId;
    public long supervisor;
    public long orientador;
    public long estudante;
    public long estagio;
    public long estudanteExterno;
    public long externo;

    public DadosPlano(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Estágio normal e externo, os dois com o estado e as datas dados. */
    public DadosPlano criar(String estado, String inicio, String fim) {
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        empresaUsuario = usuario("Empresa", null);
        empresaId = jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, usuario_responsavel_id,
                                     criado_em, atualizado_em)
                values ('TechCorp', ?, 'rh@tech.ao', 'APROVADA', true, ?, now(), now()) returning id""", Long.class,
                "NIF" + empresaUsuario, empresaUsuario);
        supervisor = usuario("Supervisor", null);
        jdbc.update("insert into supervisor (usuario_id, empresa_id) values (?, ?)", supervisor, empresaId);
        orientador = usuario("Orientador", inst);
        jdbc.update("insert into orientador (usuario_id) values (?)", orientador);

        estudante = estudante("Ana Silva", inst);
        long vaga = jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura)
                values (?, 'Vaga', 'd', 'Informática', 'REMOTO', date '2026-12-01') returning id""", Long.class, empresaId);
        long candidatura = jdbc.queryForObject(
                "insert into candidatura (estudante_id, vaga_id, estado) values (?, ?, 'CONFIRMADA') returning id",
                Long.class, estudante, vaga);
        estagio = jdbc.queryForObject("""
                insert into estagio (estudante_id, empresa_id, vaga_id, candidatura_id, supervisor_id, orientador_id, estado,
                                     externo, data_inicio, data_fim, inicio_efetivo, confirmado_em, criado_em, atualizado_em)
                values (?, ?, ?, ?, ?, ?, ?, false, cast(? as date), cast(? as date),
                        case when ? = 'EM_PREPARACAO' then null else cast(? as date) end, now(), now(), now())
                returning id""", Long.class,
                estudante, empresaId, vaga, candidatura, supervisor, orientador, estado, inicio, fim, estado, inicio);

        estudanteExterno = estudante("Bruno Costa", inst);
        long empresaExterna = jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                values ('Externa', ?, 'e@x.ao', 'EXTERNA', false, now(), now()) returning id""", Long.class,
                "EXT" + estudanteExterno);
        externo = jdbc.queryForObject("""
                insert into estagio (estudante_id, empresa_id, orientador_id, estado, externo, data_inicio, data_fim,
                                     inicio_efetivo, confirmado_em, criado_em, atualizado_em)
                values (?, ?, ?, ?, true, cast(? as date), cast(? as date),
                        case when ? = 'EM_PREPARACAO' then null else cast(? as date) end, now(), now(), now())
                returning id""", Long.class, estudanteExterno, empresaExterna, orientador, estado, inicio, fim, estado, inicio);
        return this;
    }

    public long usuario(String nome, Long instituicao) {
        int n = ++seq;
        return jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, now(), now()) returning id""", Long.class,
                nome, "plano" + n + "-" + System.nanoTime() + "@x.ao", instituicao);
    }

    private long estudante(String nome, long inst) {
        long id = usuario(nome, inst);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id) values (?, ?, ?)", id, "N" + id, inst);
        return id;
    }

    /** Insere uma atividade diretamente (estado e prazo dados). */
    public long atividade(long estagioId, String titulo, String prazo, String estado) {
        return jdbc.queryForObject("""
                insert into atividade (estagio_id, ordem, titulo, prazo, estado, lembrete_enviado, criada_em)
                values (?, 1, ?, cast(? as date), ?, false, now()) returning id""", Long.class, estagioId, titulo, prazo, estado);
    }

    public Authentication comoEmpresa() {
        return autenticacao(empresaUsuario, "EMPRESA");
    }

    public Authentication comoSupervisor() {
        return autenticacao(supervisor, "SUPERVISOR");
    }

    public Authentication comoOrientador() {
        return autenticacao(orientador, "ORIENTADOR");
    }

    public Authentication comoEstudante() {
        return autenticacao(estudante, "ESTUDANTE");
    }

    public Authentication comoEstudanteExterno() {
        return autenticacao(estudanteExterno, "ESTUDANTE");
    }
}
