package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.ia.IaProperties;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Quando o perfil de um estudante muda, calcula logo o vetor novo, depois de gravado e fora do pedido (quem gravou não
 * espera), em vez de esperar pela volta de 10 em 10 segundos. Pedidos seguidos juntam-se num só cálculo e o perfil vai
 * primeiro na fila (RepositorioVetores.reservarPendentes). Uma falha (IA em baixo) fica para a volta normal.
 */
@Component
public class CalculoImediato {

    private static final Logger log = LoggerFactory.getLogger(CalculoImediato.class);

    private final IaProperties propriedades;
    private final ProcessadorVetores processador;
    private final Executor executor;
    /** Há uma tarefa na fila ou a correr. */
    private final AtomicBoolean agendado = new AtomicBoolean();
    /** Chegou um pedido que a tarefa ainda não tratou. */
    private final AtomicBoolean porTratar = new AtomicBoolean();

    @Autowired
    public CalculoImediato(IaProperties propriedades, ProcessadorVetores processador) {
        this(propriedades, processador, Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "calculo-imediato-ia");
            t.setDaemon(true);
            return t;
        }));
    }

    CalculoImediato(IaProperties propriedades, ProcessadorVetores processador, Executor executor) {
        this.propriedades = propriedades;
        this.processador = processador;
        this.executor = executor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void aoMarcar(PerfilMarcado e) {
        if (!propriedades.ligada()) {
            return;
        }
        porTratar.set(true);
        if (agendado.compareAndSet(false, true)) {
            executor.execute(this::correr);
        }
    }

    private void correr() {
        try {
            while (porTratar.getAndSet(false)) {
                try {
                    processador.processarLote();
                } catch (RuntimeException ex) {
                    log.debug("Cálculo imediato dos vetores falhou (fica para a volta normal): {}", ex.getMessage());
                }
            }
        } finally {
            agendado.set(false);
            // Um pedido que chegou entre o fim do ciclo e a linha acima não fica à espera da volta seguinte.
            if (porTratar.get() && agendado.compareAndSet(false, true)) {
                executor.execute(this::correr);
            }
        }
    }

    @PreDestroy
    void parar() {
        if (executor instanceof ExecutorService servico) {
            servico.shutdownNow();
        }
    }
}
