package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNaoEntregue;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/** Cada atividade é fechada na sua transação: uma falha não desfaz as outras. */
class PrazosAtividadesTest {

    private final AtividadeRepository atividades = mock(AtividadeRepository.class);
    private final HistoricoAtividades historico = mock(HistoricoAtividades.class);
    private final ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
    private final PlatformTransactionManager transacoes = mock(PlatformTransactionManager.class);
    private final FalhasService falhas = mock(FalhasService.class);

    private static Atividade atrasada(long id) {
        Atividade a = new Atividade();
        a.setId(id);
        a.setEstado(EstadoAtividade.POR_SUBMETER);
        a.setPrazo(LocalDate.of(2027, 2, 9));
        return a;
    }

    @Test
    void umaFalhaNaoImpedeAsOutras() {
        Atividade a1 = atrasada(1), a2 = atrasada(2);
        when(transacoes.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(atividades.porSubmeterAtrasadas(any())).thenReturn(List.of(a1, a2));
        when(atividades.paraLembrar(any(), any())).thenReturn(List.of());
        when(atividades.findById(1L)).thenReturn(Optional.of(a1));
        when(atividades.findById(2L)).thenReturn(Optional.of(a2));
        doThrow(new IllegalStateException("conflito")).when(historico).registar(eq(a1), eq("NAO_ENTREGUE"), isNull(), isNull());

        PrazosAtividades.Resultado r = new PrazosAtividades(atividades, historico, eventos, transacoes, falhas,
                relogio("2027-02-10T10:00:00Z")).processar();

        assertThat(r.naoEntregues()).isEqualTo(1);
        assertThat(a2.getEstado()).isEqualTo(EstadoAtividade.NAO_ENTREGUE);
        verify(eventos).publishEvent(new AtividadeNaoEntregue(2L));
        verify(eventos, never()).publishEvent(new AtividadeNaoEntregue(1L));
        verify(transacoes, atLeastOnce()).rollback(any());
        verify(falhas).registar(TipoFalha.ATIVIDADE_PRAZO, "atividade:1", "Prazo da atividade #1", "conflito");
        verify(falhas, never()).registar(any(), eq("atividade:2"), any(), any());
    }
}
