package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.apoio.RelogioAjustavel;
import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.cliente.IaIndisponivelException;
import org.junit.jupiter.api.Test;


import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProcessadorVetoresJobTest {

    private final IaProperties propriedades = new IaProperties();
    private final ProcessadorVetores processador = mock(ProcessadorVetores.class);
    private final FalhasService falhas = mock(FalhasService.class);
    private final RelogioAjustavel relogio = new RelogioAjustavel("2026-11-16T10:00:00Z");
    private final ProcessadorVetoresJob job = new ProcessadorVetoresJob(propriedades, processador, falhas, relogio);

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

    @Test
    void erroDoLoteRegistaIaLote() {
        propriedades.setChave("x");
        when(processador.processarLote()).thenThrow(new IllegalStateException("x"));

        job.executar();

        verify(falhas).registar(TipoFalha.IA_LOTE, "lote", "Cálculo de vetores da IA", "x");
    }

    @Test
    void iaEmBaixoSoRegistaAos30Minutos() {
        propriedades.setChave("x");
        when(processador.processarLote()).thenThrow(new IaIndisponivelException("ligação recusada", null));

        job.executar();
        relogio.acertar("2026-11-16T10:29:00Z");
        job.executar();
        verify(falhas, never()).registar(eq(TipoFalha.IA_INDISPONIVEL), any(), any(), any());

        relogio.acertar("2026-11-16T10:30:00Z");
        job.executar();
        verify(falhas).registar(TipoFalha.IA_INDISPONIVEL, "servico", "Serviço de IA indisponível", "ligação recusada");
    }

    @Test
    void voltaBemSucedidaResolveIaIndisponivel() {
        propriedades.setChave("x");
        job.executar();                       // arranque: resolve o que tiver ficado aberto
        clearInvocations(falhas);
        when(processador.processarLote()).thenThrow(new IaIndisponivelException("em baixo", null)).thenReturn(0);

        job.executar();
        verify(falhas, never()).resolverAutomaticamente(any(), any());
        job.executar();

        verify(falhas).resolverAutomaticamente(TipoFalha.IA_INDISPONIVEL, "servico");
    }

    @Test
    void primeiraVoltaDepoisDoArranqueResolve() {
        propriedades.setChave("x");

        job.executar();
        job.executar();

        verify(falhas, times(1)).resolverAutomaticamente(TipoFalha.IA_INDISPONIVEL, "servico");
    }
}
