package com.insutec.gestao_estagios.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

/** Liga as tarefas agendadas (ex.: expiração das ofertas, vetores da IA). */
@Configuration
@EnableScheduling
public class AgendamentoConfig {

    @Bean
    public Clock relogio() {
        return Clock.systemUTC();
    }
}
