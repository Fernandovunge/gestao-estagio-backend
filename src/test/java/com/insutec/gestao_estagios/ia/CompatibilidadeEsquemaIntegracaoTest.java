package com.insutec.gestao_estagios.ia;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** V33: compatibilidade segundo a monografia (spec 2026-12-10). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class CompatibilidadeEsquemaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_compat_esquema";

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

    private boolean coluna(String tabela, String coluna) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists (select 1 from information_schema.columns where table_name = ? and column_name = ?)""",
                Boolean.class, tabela, coluna));
    }

    @Test
    void v33CriaCamposDaCompatibilidade() {
        assertThat(List.of("so_cursos_indicados", "ano_minimo", "modalidade_exigida")).allMatch(c -> coluna("vaga", c));
        assertThat(coluna("candidatura", "elegivel")).isTrue();
        assertThat(coluna("estudante_area_interesse", "area_interesse_id")).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from area_interesse", Integer.class)).isEqualTo(10);
        String defs = String.join(" ", jdbc.queryForList("""
                select pg_get_constraintdef(c.oid) from pg_constraint c join pg_class t on t.oid = c.conrelid
                where t.relname = 'vetor_ia' and c.conname = 'ck_vetor_ia_tipo'""", String.class));
        assertThat(defs).contains("INTERESSES");
    }
}
