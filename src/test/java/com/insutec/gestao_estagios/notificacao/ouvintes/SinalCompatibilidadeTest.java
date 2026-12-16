package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.ia.vetores.CompatibilidadeRecalculada;
import com.insutec.gestao_estagios.notificacao.service.CanalTempoReal;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class SinalCompatibilidadeTest {

    private final CanalTempoReal canal = mock(CanalTempoReal.class);

    @Test
    void avisaAsPaginasAbertasDeCadaEstudante() {
        new SinalCompatibilidade(canal).aoRecalcular(new CompatibilidadeRecalculada(Set.of(5L, 6L)));
        verify(canal).sinal(5L, "compatibilidade", Map.of());
        verify(canal).sinal(6L, "compatibilidade", Map.of());
        verifyNoMoreInteractions(canal);
    }
}
