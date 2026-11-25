package com.insutec.gestao_estagios.candidaturas;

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

/** V28: a regra "um só" passa da candidatura confirmada para o estágio não interrompido. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class UmEstagioAtivoEsquemaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_um_estagio_ativo";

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

    private List<String> indice(String nome) {
        return jdbc.queryForList("select indexdef from pg_indexes where indexname = ?", String.class, nome);
    }

    @Test
    void candidaturaConfirmadaJaNaoEUnicaPorEstudante() {
        // Depois de uma interrupção, a antiga fica CONFIRMADA e o estudante pode confirmar outra.
        assertThat(indice("uk_candidatura_confirmada_estudante")).isEmpty();
    }

    @Test
    void umSoEstagioNaoInterrompidoPorEstudante() {
        assertThat(indice("uk_estagio_ativo_estudante")).singleElement().asString()
                .contains("UNIQUE", "(estudante_id)", "INTERROMPIDO");
    }
}
