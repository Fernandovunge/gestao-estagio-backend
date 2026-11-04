package com.insutec.gestao_estagios.notificacao;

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
