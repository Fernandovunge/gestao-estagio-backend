package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.cliente.ClienteIa;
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
    /** A IA em baixo só passa a falha para o ADMIN ao fim deste tempo seguido. */
    static final Duration TOLERANCIA_EM_BAIXO = Duration.ofMinutes(30);
    private static final String CHAVE_SERVICO = "servico";

    private final IaProperties propriedades;
    private final ProcessadorVetores processador;
    private final ClienteIa cliente;
    private final FalhasService falhas;
    private final Clock relogio;
    private Instant ultimoAviso;
    /** Desde quando a IA não responde (null = está a responder). */
    private Instant emBaixoDesde;
    /** Ao arrancar, uma falha "IA indisponível" pode ter ficado aberta: a primeira volta boa resolve-a. */
    private boolean precisaResolver = true;

    public ProcessadorVetoresJob(IaProperties propriedades, ProcessadorVetores processador, ClienteIa cliente,
                                 FalhasService falhas, Clock relogio) {
        this.cliente = cliente;
        this.propriedades = propriedades;
        this.processador = processador;
        this.falhas = falhas;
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
            // Um lote sem trabalho não chama a IA: só a saúde confirma que voltou.
            if (precisaResolver || emBaixoDesde != null) {
                if (cliente.saude().isPresent()) {
                    falhas.resolverAutomaticamente(TipoFalha.IA_INDISPONIVEL, CHAVE_SERVICO);
                    precisaResolver = false;
                    emBaixoDesde = null;
                } else if (emBaixoDesde != null) {
                    contarEmBaixo("O serviço de IA não responde à verificação de saúde.");
                }
            }
        } catch (IaIndisponivelException e) {
            contarEmBaixo(e.getMessage());
            Instant agora = Instant.now(relogio);
            if (ultimoAviso == null || Duration.between(ultimoAviso, agora).compareTo(INTERVALO_AVISOS) >= 0) {
                ultimoAviso = agora;
                log.warn("Serviço de IA indisponível ({}): os vetores ficam pendentes. {}",
                        propriedades.getUrl(), e.getMessage());
            }
        } catch (RuntimeException e) {
            log.error("Erro ao processar os vetores da IA: {}", e.getMessage(), e);
            falhas.registar(TipoFalha.IA_LOTE, "lote", "Cálculo de vetores da IA", e.getMessage());
        }
    }

    /** A IA não respondeu: conta desde quando e, ao fim de 30 minutos seguidos, passa a falha ao ADMIN. */
    private void contarEmBaixo(String mensagem) {
        Instant agora = Instant.now(relogio);
        if (emBaixoDesde == null) {
            emBaixoDesde = agora;
        }
        if (Duration.between(emBaixoDesde, agora).compareTo(TOLERANCIA_EM_BAIXO) >= 0) {
            falhas.registar(TipoFalha.IA_INDISPONIVEL, CHAVE_SERVICO, "Serviço de IA indisponível", mensagem);
        }
    }
}
