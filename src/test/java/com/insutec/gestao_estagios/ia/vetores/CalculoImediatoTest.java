package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.cliente.IaIndisponivelException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CalculoImediatoTest {

    private final IaProperties propriedades = new IaProperties();
    private final ProcessadorVetores processador = mock(ProcessadorVetores.class);
    private final List<Runnable> tarefas = new ArrayList<>();
    private final CalculoImediato calculo = new CalculoImediato(propriedades, processador, tarefas::add);

    private void correrTarefas() {
        while (!tarefas.isEmpty()) {
            tarefas.removeFirst().run();
        }
    }

    @Test
    void comAIaLigadaCalculaLogoDepoisDeGravar() {
        propriedades.setChave("x");
        calculo.aoMarcar(new PerfilMarcado(5L));
        correrTarefas();
        verify(processador).processarLote();
    }

    @Test
    void comAIaDesligadaNaoFazNada() {
        calculo.aoMarcar(new PerfilMarcado(5L));
        correrTarefas();
        assertThat(tarefas).isEmpty();
        verifyNoInteractions(processador);
    }

    @Test
    void umaFalhaFicaParaAVoltaDosDezSegundos() {
        propriedades.setChave("x");
        when(processador.processarLote()).thenThrow(new IaIndisponivelException("em baixo", null));
        calculo.aoMarcar(new PerfilMarcado(5L));
        assertThatCode(this::correrTarefas).doesNotThrowAnyException();
        // A seguir volta a funcionar normalmente.
        calculo.aoMarcar(new PerfilMarcado(5L));
        assertThatCode(this::correrTarefas).doesNotThrowAnyException();
        verify(processador, times(2)).processarLote();
    }

    @Test
    void variosPedidosSeguidosJuntamSeNumSoCalculo() {
        propriedades.setChave("x");
        calculo.aoMarcar(new PerfilMarcado(5L));
        calculo.aoMarcar(new PerfilMarcado(5L));
        calculo.aoMarcar(new PerfilMarcado(6L));
        assertThat(tarefas).hasSize(1);
        correrTarefas();
        verify(processador).processarLote();
    }

    @Test
    void umPedidoQueChegaDuranteOCalculoNaoSePerde() {
        propriedades.setChave("x");
        AtomicInteger voltas = new AtomicInteger();
        when(processador.processarLote()).thenAnswer(inv -> {
            if (voltas.incrementAndGet() == 1) {
                calculo.aoMarcar(new PerfilMarcado(6L));
            }
            return 1;
        });
        calculo.aoMarcar(new PerfilMarcado(5L));
        correrTarefas();
        verify(processador, times(2)).processarLote();
    }
}
