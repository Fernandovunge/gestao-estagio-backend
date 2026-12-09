package com.insutec.gestao_estagios.estagios.eventos;

import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.service.TransicoesEstagio;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class ArranqueImediatoTest {

    private final TransicoesEstagio transicoes = mock(TransicoesEstagio.class);
    private final ArranqueImediato ouvinte = new ArranqueImediato(transicoes);

    @Test
    void oQueAcabaAPreparacaoTentaArrancarLogo() {
        for (EventoEstagio ev : EnumSet.of(EventoEstagio.CRIADO, EventoEstagio.PREPARADO, EventoEstagio.ORIENTADOR_ATRIBUIDO,
                EventoEstagio.HORARIO_ALTERADO, EventoEstagio.ACOMPANHAMENTO_DEFINIDO)) {
            ouvinte.aoRegistar(new EstagioRegistado(7L, ev, 1L, null));
        }
        verify(transicoes, times(5)).iniciarSePronto(7L);
    }

    @Test
    void oRestoNaoTenta() {
        for (EventoEstagio ev : EnumSet.of(EventoEstagio.INICIADO, EventoEstagio.CONCLUIDO, EventoEstagio.INTERROMPIDO,
                EventoEstagio.SUPERVISOR_TROCADO, EventoEstagio.DATA_FIM_ALTERADA, EventoEstagio.PEDIDO_INTERRUPCAO,
                EventoEstagio.PEDIDO_RECUSADO)) {
            ouvinte.aoRegistar(new EstagioRegistado(7L, ev, 1L, null));
        }
        verify(transicoes, never()).iniciarSePronto(anyLong());
    }

    @Test
    void umaFalhaNaoChegaAQuemAtribuiu() {
        when(transicoes.iniciarSePronto(7L)).thenThrow(new IllegalStateException("base em baixo"));
        assertThatCode(() -> ouvinte.aoRegistar(new EstagioRegistado(7L, EventoEstagio.ORIENTADOR_ATRIBUIDO, 1L, null)))
                .doesNotThrowAnyException();
    }
}
