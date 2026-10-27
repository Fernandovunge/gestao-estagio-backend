package com.insutec.gestao_estagios.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Liga as tarefas agendadas (ex.: expiração das ofertas de estágio). */
@Configuration
@EnableScheduling
public class AgendamentoConfig {
}
