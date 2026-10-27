package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.cliente.IaIndisponivelException;
import org.junit.jupiter.api.Test;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProcessadorVetoresJobTest {

    private final IaProperties propriedades = new IaProperties();
    private final ProcessadorVetores processador = mock(ProcessadorVetores.class);
    private final ProcessadorVetoresJob job = new ProcessadorVetoresJob(propriedades, processador,
            Clock.systemUTC());

    @Test
    void desligadaNaoProcessa() {
        propriedades.setChave("");
        job.executar();
        verifyNoInteractions(processador);
    }

    @Test
    void ligadaProcessa() {
        propriedades.setChave("x");
        job.executar();
        verify(processador).processarLote();
    }

    @Test
    void reveOutrosModelosAntesEMesmoComPythonEmBaixo() {
        propriedades.setChave("x");
        when(processador.processarLote()).thenThrow(new IaIndisponivelException("em baixo", null));
        job.executar();
        org.mockito.InOrder ordem = org.mockito.Mockito.inOrder(processador);
        ordem.verify(processador).reverOutrosModelos();
        ordem.verify(processador).processarLote();
    }

    @Test
    void pythonEmBaixoNaoRebentaATarefa() {
        propriedades.setChave("x");
        when(processador.processarLote()).thenThrow(new IaIndisponivelException("em baixo", null));
        assertThatCode(job::executar).doesNotThrowAnyException();
        assertThatCode(job::executar).doesNotThrowAnyException();
    }
}
