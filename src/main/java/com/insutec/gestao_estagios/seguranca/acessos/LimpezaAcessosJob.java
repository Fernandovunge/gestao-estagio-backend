package com.insutec.gestao_estagios.seguranca.acessos;

import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Apaga os registos de acesso mais antigos que a retenção (180 dias). */
@Component
public class LimpezaAcessosJob {

    private static final Logger log = LoggerFactory.getLogger(LimpezaAcessosJob.class);

    private final RegistoAcessosService registoAcessos;
    private final SegurancaProperties propriedades;
    private final Clock relogio;

    public LimpezaAcessosJob(RegistoAcessosService registoAcessos, SegurancaProperties propriedades, Clock relogio) {
        this.registoAcessos = registoAcessos;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    @Scheduled(cron = "${app.seguranca.limpeza-acessos-cron:0 0 3 * * *}", zone = "Africa/Luanda")
    public void limpar() {
        Instant limite = Instant.now(relogio).minus(Duration.ofDays(propriedades.getRetencaoAcessosDias()));
        int apagados = registoAcessos.apagarAnteriores(limite);
        if (apagados > 0) {
            log.info("Registo de acessos: {} registos anteriores a {} apagados", apagados, limite);
        }
    }
}
