package com.insutec.gestao_estagios.cursos;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** V26: plano do curso, estágio interno e empresa INTERNA (spec 2026-11-23). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class PlanoCursoEsquemaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_curso";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private JdbcTemplate jdbc;

    private String restricao(String nome) {
        return jdbc.queryForObject("select pg_get_constraintdef(oid) from pg_constraint where conname = ?", String.class, nome);
    }

    private boolean coluna(String tabela, String coluna) {
        return jdbc.queryForObject("select count(*) from information_schema.columns where table_name = ? and column_name = ?",
                Integer.class, tabela, coluna) == 1;
    }

    @Test
    void internoEExternoNaoPodemSerAmbos() {
        assertThat(restricao("ck_estagio_tipo")).contains("interno").contains("externo").containsIgnoringCase("not");
        assertThat(coluna("estagio", "interno")).isTrue();
        assertThat(coluna("estagio", "setor")).isTrue();
        // O interno nasce sem candidatura; o estágio numa empresa continua a precisar da candidatura e da vaga (V14).
        assertThat(restricao("ck_estagio_origem")).contains("interno").contains("candidatura_id IS NOT NULL")
                .contains("vaga_id IS NOT NULL");
    }

    @Test
    void empresaAceitaInterna() {
        assertThat(restricao("ck_empresa_estado_aprovacao")).contains("'INTERNA'").contains("'EXTERNA'");
    }

    @Test
    void horasDoModuloPositivas() {
        assertThat(restricao("ck_plano_curso_modulo_horas")).contains("horas").contains("> (0)");
        assertThat(coluna("atividade_fase", "horas")).isTrue();
        assertThat(coluna("atividade", "prazo_calculado")).isTrue();
    }

    @Test
    void umPlanoPorCurso() {
        assertThat(restricao("uk_plano_curso_curso")).contains("UNIQUE (curso_id)");
        assertThat(coluna("plano_curso_atividade", "titulo")).isTrue();
    }
}
