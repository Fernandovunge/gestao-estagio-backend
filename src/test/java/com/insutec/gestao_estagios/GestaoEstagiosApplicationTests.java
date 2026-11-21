package com.insutec.gestao_estagios;

import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.junit.jupiter.api.AfterAll;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class GestaoEstagiosApplicationTests {

    private static final String BASE = "gestao_estagios_it_arranque";

    /** Base própria: nunca a de desenvolvimento (ver TestesUsamBaseTemporariaTest). */
    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
        registo.add("app.bootstrap-admin.nome", () -> "");
        registo.add("app.bootstrap-admin.email", () -> "");
        registo.add("app.bootstrap-admin.senha", () -> "");
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

	@Test
	void contextLoads() {
	}

}
