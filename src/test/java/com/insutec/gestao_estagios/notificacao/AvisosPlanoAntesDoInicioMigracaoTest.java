package com.insutec.gestao_estagios.notificacao;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.DadosPlano;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V23: os avisos PLANO_ALTERADO enviados antes de o estágio começar (antes da spec 2026-11-20) saem das caixas
 * dos estudantes, porque o plano ainda é interno da empresa. Os de estágios já começados ficam.
 */
class AvisosPlanoAntesDoInicioMigracaoTest {

    private static final String BASE = "gestao_estagios_it_v23_avisos";

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    private static Flyway flyway(String url, String alvo) {
        return Flyway.configure().dataSource(url, BaseTemporaria.utilizador(), BaseTemporaria.senha())
                .locations("classpath:db/migration").target(alvo).load();
    }

    private static void aviso(JdbcTemplate jdbc, long destinatario, String tipo, long estagio) {
        jdbc.update("""
                insert into notificacao (destinatario_id, tipo, titulo, mensagem, link, referencia, criada_em)
                values (?, ?, 'Título', 'Mensagem', '/estudante/estagio', ?, now())""",
                destinatario, tipo, "plano:" + estagio);
    }

    @Test
    void apagaSoOsAvisosDoPlanoDeEstagiosQueAindaNaoComecaram() {
        String url = BaseTemporaria.criar(BASE);
        flyway(url, "22").migrate();
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(url, BaseTemporaria.utilizador(), BaseTemporaria.senha()));

        DadosPlano preparacao = new DadosPlano(jdbc).criar("EM_PREPARACAO", "2027-03-01", "2027-03-30");
        DadosPlano interrompido = new DadosPlano(jdbc).criar("INTERROMPIDO", "2027-03-01", "2027-03-30");
        jdbc.update("update estagio set inicio_efetivo = null where id = ?", interrompido.estagio);
        DadosPlano emCurso = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-30");
        jdbc.update("update estagio set inicio_efetivo = data_inicio where id = ?", emCurso.estagio);

        aviso(jdbc, preparacao.estudante, "PLANO_ALTERADO", preparacao.estagio);
        aviso(jdbc, interrompido.estudante, "PLANO_ALTERADO", interrompido.estagio);
        aviso(jdbc, emCurso.estudante, "PLANO_ALTERADO", emCurso.estagio);
        aviso(jdbc, preparacao.estudante, "ESTAGIO_PREPARADO", preparacao.estagio);

        flyway(url, "latest").migrate();

        assertThat(jdbc.queryForList("select destinatario_id from notificacao where tipo = 'PLANO_ALTERADO'", Long.class))
                .containsExactly(emCurso.estudante);
        assertThat(jdbc.queryForObject("select count(*) from notificacao where tipo = 'ESTAGIO_PREPARADO'", Long.class))
                .isEqualTo(1L);
    }
}
