package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.cliente.IaIndisponivelException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Calcula os vetores pendentes em segundo plano. Com a IA desligada, não faz nada. */
@Component
public class ProcessadorVetoresJob {

    private static final Logger log = LoggerFactory.getLogger(ProcessadorVetoresJob.class);
    private static final Duration INTERVALO_AVISOS = Duration.ofMinutes(5);

    private final IaProperties propriedades;
    private final ProcessadorVetores processador;
    private final Clock relogio;
    private Instant ultimoAviso;

    public ProcessadorVetoresJob(IaProperties propriedades, ProcessadorVetores processador, Clock relogio) {
        this.propriedades = propriedades;
        this.processador = processador;
        this.relogio = relogio;
    }

    @Scheduled(fixedDelayString = "${app.ia.intervalo-ms:10000}")
    public void executar() {
        if (!propriedades.ligada()) {
            return;
        }
        try {
            processador.reverOutrosModelos();
            processador.processarLote();
        } catch (IaIndisponivelException e) {
            Instant agora = Instant.now(relogio);
            if (ultimoAviso == null || Duration.between(ultimoAviso, agora).compareTo(INTERVALO_AVISOS) >= 0) {
                ultimoAviso = agora;
                log.warn("Serviço de IA indisponível ({}): os vetores ficam pendentes. {}",
                        propriedades.getUrl(), e.getMessage());
            }
        } catch (RuntimeException e) {
            log.error("Erro ao processar os vetores da IA: {}", e.getMessage(), e);
        }
    }
}
