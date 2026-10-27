package com.insutec.gestao_estagios.candidaturas.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Marca como EXPIRADA as ofertas cujo prazo de resposta terminou. */
@Component
public class ExpiracaoOfertasJob {

    private static final Logger log = LoggerFactory.getLogger(ExpiracaoOfertasJob.class);

    private final EncerramentoCandidaturas encerramento;

    public ExpiracaoOfertasJob(EncerramentoCandidaturas encerramento) {
        this.encerramento = encerramento;
    }

    @Scheduled(cron = "${app.candidaturas.expiracao-cron}", zone = "Africa/Luanda")
    public void executar() {
        int expiradas = encerramento.expirarOfertasVencidas(Instant.now());
        if (expiradas > 0) {
            log.info("{} oferta(s) de estágio expirada(s) por falta de resposta.", expiradas);
        }
    }
}
