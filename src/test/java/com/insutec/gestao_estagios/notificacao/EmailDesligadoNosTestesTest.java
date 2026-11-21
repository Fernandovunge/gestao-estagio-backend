package com.insutec.gestao_estagios.notificacao;

import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.junit.jupiter.api.AfterAll;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.notificacao.service.EnvioEmail;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Os testes arrancam a aplicação contra a base do .env. Mesmo com o Gmail configurado no .env
 * (aqui simulado com MAIL_HOST), não podem enviar emails reais nem mexer na fila dessa base.
 */
@SpringBootTest(properties = {
        "MAIL_HOST=smtp.example.org",
        "app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class EmailDesligadoNosTestesTest {

    private static final String BASE = "gestao_estagios_it_email_desligado";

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

    @Autowired private EnvioEmail envio;
    @Autowired private Environment ambiente;

    @Test
    void emailDesligadoMesmoComMailHostNoEnv() {
        assertThat(envio.ligado()).isFalse();
    }

    @Test
    void filaDeEmailNaoCorreDuranteOsTestes() {
        assertThat(ambiente.getProperty("app.email.atraso-inicial-ms", Long.class, 0L)).isGreaterThanOrEqualTo(3_600_000L);
    }
}
