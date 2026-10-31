package com.insutec.gestao_estagios.avaliacao;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Regras da avaliação segundo o regulamento do INSUTEC (spec da Fase 5). */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.avaliacao")
public class AvaliacaoProperties {
    /** Mínimo de horas de estágio (regulamento: 80 h). */
    private int horasMinimas = 80;
}
