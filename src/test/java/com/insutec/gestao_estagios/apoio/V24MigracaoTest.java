package com.insutec.gestao_estagios.apoio;

import com.insutec.gestao_estagios.estagios.DadosPlano;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V24: atributos novos; o telefone do supervisor passa para a conta sem perder nada (spec 2026-11-21). */
class V24MigracaoTest {

    private static final String BASE = "gestao_estagios_it_v24";

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    private static Flyway flyway(String url, String alvo) {
        return Flyway.configure().dataSource(url, BaseTemporaria.utilizador(), BaseTemporaria.senha())
                .locations("classpath:db/migration").target(alvo).load();
    }

    @Test
    void telefoneDoSupervisorPassaParaAContaEColunasNovas() {
        String url = BaseTemporaria.criar(BASE);
        flyway(url, "23").migrate();
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(url, BaseTemporaria.utilizador(), BaseTemporaria.senha()));

        DadosPlano a = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-30");
        DadosPlano b = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-30");
        jdbc.update("update supervisor set telefone = '923456789' where usuario_id = ?", a.supervisor);
        jdbc.update("update supervisor set telefone = 'ext. 12' where usuario_id = ?", b.supervisor);

        flyway(url, "latest").migrate();

        assertThat(jdbc.queryForObject("select telefone from usuario where id = ?", String.class, a.supervisor))
                .isEqualTo("+244 923 456 789");
        assertThat(jdbc.queryForObject("select telefone from usuario where id = ?", String.class, b.supervisor))
                .isEqualTo("ext. 12");
        assertThat(jdbc.queryForObject("""
                select count(*) from information_schema.columns
                where table_name = 'supervisor' and column_name = 'telefone'""", Long.class)).isZero();
        for (String coluna : new String[]{"supervisor.departamento", "supervisor.formacao", "orientador.area_especialidade",
                "estudante.numero_bi", "estudante.emergencia_nome", "estudante.emergencia_parentesco",
                "estudante.emergencia_telefone", "estudante.turma", "estudante.turno", "empresa.representante_nome",
                "empresa.representante_cargo", "empresa.website"}) {
            String[] p = coluna.split("\\.");
            assertThat(jdbc.queryForObject("select count(*) from information_schema.columns where table_name = ? and column_name = ?",
                    Long.class, p[0], p[1])).as(coluna).isEqualTo(1L);
        }
        assertThat(jdbc.queryForObject("select count(*) from information_schema.tables where table_name = 'alteracao_email'",
                Long.class)).isEqualTo(1L);

        assertThatThrownBy(() -> jdbc.update("update estudante set turno = 'NOITE' where usuario_id = ?", a.estudante))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("update estudante set numero_bi = '000000000LA000' where usuario_id = ?", a.estudante);
        assertThatThrownBy(() -> jdbc.update("update estudante set numero_bi = '000000000LA000' where usuario_id = ?", b.estudante))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
