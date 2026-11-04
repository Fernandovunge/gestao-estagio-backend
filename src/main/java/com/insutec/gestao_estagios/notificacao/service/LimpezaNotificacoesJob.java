package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Apaga, de madrugada, os avisos lidos há mais de 90 dias. */
@Component
public class LimpezaNotificacoesJob {

    private static final Logger log = LoggerFactory.getLogger(LimpezaNotificacoesJob.class);

    static final Duration RETENCAO_LIDAS = Duration.ofDays(90);

    private final NotificacaoRepository repositorio;
    private final Clock relogio;

    public LimpezaNotificacoesJob(NotificacaoRepository repositorio, Clock relogio) {
        this.repositorio = repositorio;
        this.relogio = relogio;
    }

    @Scheduled(cron = "${app.notificacoes.limpeza-cron:0 30 3 * * *}", zone = "Africa/Luanda")
    public void limpar() {
        int apagadas = repositorio.apagarLidasAntesDe(Instant.now(relogio).minus(RETENCAO_LIDAS));
        if (apagadas > 0) {
            log.info("Notificações: {} avisos lidos há mais de 90 dias apagados", apagadas);
        }
    }
}
