package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.function.Predicate;

/** De hora a hora: inicia os estágios prontos e conclui os que terminaram. */
@Component
public class TransicoesEstagioJob {

    private static final Logger log = LoggerFactory.getLogger(TransicoesEstagioJob.class);

    private final EstagioRepository estagioRepository;
    private final TransicoesEstagio transicoes;
    private final PrazosAtividades prazos;
    private final FalhasService falhas;

    public TransicoesEstagioJob(EstagioRepository estagioRepository, TransicoesEstagio transicoes,
                                PrazosAtividades prazos, FalhasService falhas) {
        this.falhas = falhas;
        this.estagioRepository = estagioRepository;
        this.transicoes = transicoes;
        this.prazos = prazos;
    }

    @Scheduled(cron = "${app.estagios.transicoes-cron:0 5 * * * *}", zone = "Africa/Luanda")
    public void executar() {
        int iniciados = percorrer(EstadoEstagio.EM_PREPARACAO, transicoes::iniciarSePronto);
        int concluidos = percorrer(EstadoEstagio.EM_CURSO, transicoes::concluirSeTerminado);
        if (iniciados + concluidos > 0) {
            log.info("Estágios: {} iniciados, {} concluídos", iniciados, concluidos);
        }
        // Plano de atividades: prazos falhados e lembretes; uma falha aqui não afeta as transições.
        try {
            PrazosAtividades.Resultado r = prazos.processar();
            if (r.naoEntregues() + r.lembretes() > 0) {
                log.info("Atividades: {} não entregues, {} lembretes", r.naoEntregues(), r.lembretes());
            }
        } catch (RuntimeException ex) {
            log.warn("Os prazos das atividades falharam: {}", ex.getMessage());
            falhas.registar(TipoFalha.ATIVIDADE_PRAZO, "prazos", "Prazos das atividades", ex.getMessage());
        }
    }

    /** Um erro num estágio não trava os outros. */
    private int percorrer(EstadoEstagio estado, Predicate<Long> acao) {
        int feitos = 0;
        for (Long id : estagioRepository.idsPorEstado(estado)) {
            try {
                if (acao.test(id)) {
                    feitos++;
                }
            } catch (RuntimeException ex) {
                log.warn("Estágio {}: a transição automática falhou: {}", id, ex.getMessage());
                String o = estado == EstadoEstagio.EM_PREPARACAO ? "Início" : "Fim";
                falhas.registar(TipoFalha.ESTAGIO_TRANSICAO, "estagio:" + id,
                        o + " automático do estágio #" + id, ex.getMessage());
            }
        }
        return feitos;
    }
}
