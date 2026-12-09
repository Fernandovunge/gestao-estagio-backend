package com.insutec.gestao_estagios.estagios.eventos;

import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.service.TransicoesEstagio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.EnumSet;
import java.util.Set;

/**
 * Quando uma mudança pode ter acabado a preparação (orientador atribuído, supervisor e horário definidos…), tenta
 * arrancar o estágio logo, depois de gravada, em vez de esperar pela volta de hora a hora. As regras são as de sempre
 * (TransicoesEstagio.iniciarSePronto): só arranca na data e hora de início e sem pendências. Uma falha fica para a volta.
 */
@Component
public class ArranqueImediato {

    private static final Logger log = LoggerFactory.getLogger(ArranqueImediato.class);
    private static final Set<EventoEstagio> PODEM_ACABAR_A_PREPARACAO = EnumSet.of(EventoEstagio.CRIADO,
            EventoEstagio.PREPARADO, EventoEstagio.ORIENTADOR_ATRIBUIDO, EventoEstagio.HORARIO_ALTERADO,
            EventoEstagio.ACOMPANHAMENTO_DEFINIDO);

    private final TransicoesEstagio transicoes;

    public ArranqueImediato(TransicoesEstagio transicoes) {
        this.transicoes = transicoes;
    }

    @TransactionalEventListener
    public void aoRegistar(EstagioRegistado ev) {
        if (!PODEM_ACABAR_A_PREPARACAO.contains(ev.evento())) {
            return;
        }
        try {
            transicoes.iniciarSePronto(ev.estagioId());
        } catch (RuntimeException ex) {
            log.warn("Estágio {}: o arranque logo a seguir a {} falhou (fica para a volta): {}", ev.estagioId(), ev.evento(),
                    ex.getMessage());
        }
    }
}
