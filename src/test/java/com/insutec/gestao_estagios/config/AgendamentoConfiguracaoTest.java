package com.insutec.gestao_estagios.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class AgendamentoConfiguracaoTest {

    /**
     * Com uma só thread, uma ronda de email lenta (SMTP com 10 s de limite) atrasava o ping do SSE,
     * a expiração das ofertas e as transições dos estágios.
     */
    @Test
    void tarefasAgendadasTemVariasThreads() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yaml"));
        Properties p = yaml.getObject();

        assertThat(Integer.parseInt(p.getProperty("spring.task.scheduling.pool.size", "1"))).isGreaterThanOrEqualTo(4);
    }
}
