package com.insutec.gestao_estagios.ia.compatibilidade;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * No arranque, calcula segundo a monografia as candidaturas ativas que ainda não têm elegibilidade
 * (as que existiam antes da V33). Depois da primeira vez não encontra nenhuma.
 */
@Component
public class RecalculoInicial implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RecalculoInicial.class);

    private final ServicoCompatibilidade compatibilidade;

    public RecalculoInicial(ServicoCompatibilidade compatibilidade) {
        this.compatibilidade = compatibilidade;
    }

    @Override
    public void run(ApplicationArguments args) {
        int n = compatibilidade.recalcularSemElegibilidade();
        if (n > 0) {
            log.info("Compatibilidade recalculada segundo a monografia em {} candidatura(s).", n);
        }
    }
}
