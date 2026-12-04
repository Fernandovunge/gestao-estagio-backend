package com.insutec.gestao_estagios.relatorios.empresa;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

/** Dados de teste dos relatórios, escritos diretamente na base. */
class DadosRelatorios {

    private final JdbcTemplate jdbc;
    private final AtomicInteger seq = new AtomicInteger();

    DadosRelatorios(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    static Timestamp t(String instante) {
        return Timestamp.from(Instant.parse(instante));
    }

    static Date d(String dia) {
        return Date.valueOf(LocalDate.parse(dia));
    }

    long insutec() {
        return jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
    }

    long curso(long instituicao, String nome) {
        return jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, ?) returning id", Long.class, instituicao, nome);
    }

    void ano(long instituicao, String inicio, String fim) {
        jdbc.update("insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2026/2027', ?, ?, true)",
                instituicao, d(inicio), d(fim));
    }

    long usuario(String papel, Long instituicao, String nome) {
        int n = seq.incrementAndGet();
        Long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, now(), now()) returning id
                """, Long.class, nome, "r" + n + "@x.ao", instituicao);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    long estudante(long instituicao, long curso, String nome) {
        long id = usuario("ESTUDANTE", instituicao, nome);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (?, ?, ?, ?)",
                id, "N" + id, instituicao, curso);
        return id;
    }

    /** Empresa aprovada com o responsável (papel EMPRESA); devolve o id da empresa. */
    long empresa(String nome) {
        long responsavel = usuario("EMPRESA", null, "Responsável " + nome);
        return jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, usuario_responsavel_id, criado_em, atualizado_em)
                values (?, ?, ?, 'APROVADA', true, ?, now(), now()) returning id
                """, Long.class, nome, "54170893" + seq.incrementAndGet(), "e" + seq.get() + "@x.ao", responsavel);
    }

    long responsavel(long empresa) {
        return jdbc.queryForObject("select usuario_responsavel_id from empresa where id = ?", Long.class, empresa);
    }

    long supervisor(long empresa, String nome) {
        long id = usuario("SUPERVISOR", null, nome);
        jdbc.update("insert into supervisor (usuario_id, empresa_id) values (?, ?)", id, empresa);
        return id;
    }

    long vaga(long empresa, String titulo, String publicada, int lugares) {
        return jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura, estado,
                                  numero_vagas, data_publicacao, criado_em, atualizado_em)
                values (?, ?, 'Descrição', 'Informática', 'PRESENCIAL', '2027-06-30', 'PUBLICADA', ?, ?, now(), now()) returning id
                """, Long.class, empresa, titulo, lugares, t(publicada));
    }

    long candidatura(long estudante, long vaga, String submetida, String estado) {
        return jdbc.queryForObject("""
                insert into candidatura (vaga_id, estudante_id, estado, submetida_em, atualizada_em)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, vaga, estudante, estado, t(submetida), t(submetida));
    }

    void prazoResposta(long candidatura, String prazo) {
        jdbc.update("update candidatura set prazo_resposta = ? where id = ?", t(prazo), candidatura);
    }

    void historicoCandidatura(long candidatura, String estadoNovo, String quando) {
        jdbc.update("insert into historico_candidatura (candidatura_id, estado_novo, origem, ocorrido_em) values (?, ?, 'EMPRESA', ?)",
                candidatura, estadoNovo, t(quando));
    }

    /** Estágio de segunda a sexta, 40 h semanais, das 08:00 às 17:00. */
    long estagio(long estudante, long empresa, long vaga, long candidatura, Long supervisor, String estado,
                 String inicio, String fim, String inicioEfetivo) {
        return jdbc.queryForObject("""
                insert into estagio (candidatura_id, estudante_id, vaga_id, empresa_id, supervisor_id, estado, data_inicio, data_fim,
                                     inicio_efetivo, horas_semanais, dias_trabalho, modalidade, hora_entrada, hora_saida, pausa_minutos,
                                     confirmado_em, criado_em, atualizado_em)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, 40, 'MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY', 'REMOTO', '08:00', '17:00', 60,
                        now(), now(), now()) returning id
                """, Long.class, candidatura, estudante, vaga, empresa, supervisor, estado, d(inicio), d(fim),
                inicioEfetivo == null ? null : d(inicioEfetivo));
    }

    void evento(long estagio, String evento, String quando) {
        jdbc.update("insert into estagio_historico (estagio_id, evento, origem, criado_em) values (?, ?, 'SISTEMA', ?)",
                estagio, evento, t(quando));
    }

    void atividade(long estagio, String titulo, String prazo, String estado) {
        jdbc.update("""
                insert into atividade (estagio_id, ordem, titulo, prazo, estado, criada_em, versao, prazo_calculado, lembrete_enviado)
                values (?, (select coalesce(max(ordem), 0) + 1 from atividade where estagio_id = ?), ?, ?, ?, now(), 0, false, false)
                """, estagio, estagio, titulo, d(prazo), estado);
    }

    void registo(long estagio, String dia, String estado, String submetido) {
        jdbc.update("insert into registo_diario (estagio_id, data, estado, no_prazo, submetido_em) values (?, ?, ?, true, ?)",
                estagio, d(dia), estado, t(submetido));
    }
}
