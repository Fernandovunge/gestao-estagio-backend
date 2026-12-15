package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.estagios.CenarioEstagio.*;
import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransicoesEstagioTest {

    @Mock private EstagioRepository estagioRepository;
    @Mock private DocumentacaoService documentacaoService;
    @Mock private HistoricoEstagios historico;
    @Mock private AvaliacaoRepository avaliacaoRepository;
    @Mock private ProntidaoPlano prontidaoPlano;
    @Mock private PlanoEstagioService planoEstagio;
    @Mock private RecalculoPrazos recalculo;

    private static final SituacaoDocumental OK = new SituacaoDocumental(true, true, List.of(), List.of(), List.of());

    /** hoje (Luanda) = dia indicado; 10:00 UTC = 11:00 em Luanda. */
    private TransicoesEstagio em(String dia) {
        return new TransicoesEstagio(estagioRepository, documentacaoService, historico, avaliacaoRepository,
                prontidaoPlano, planoEstagio, recalculo, relogio(dia + "T10:00:00Z"));
    }

    private Estagio pronto(LocalDate inicio, LocalDate fim) {
        Estagio e = estagioPronto(1, inicio, fim);
        when(estagioRepository.findByIdParaAtualizar(1L)).thenReturn(Optional.of(e));
        lenient().when(documentacaoService.situacao(10L)).thenReturn(OK);
        lenient().when(prontidaoPlano.pronto(e)).thenReturn(true);
        return e;
    }

    @Test
    void internoRecalculaOsPrazosNoArranque() {
        Estagio e = pronto(LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        e.setInterno(true);
        assertThat(em("2026-11-04").iniciarSePronto(1L)).isTrue();
        org.mockito.Mockito.verify(recalculo).recalcularNoArranque(e);
        assertThat(e.getInicioEfetivo()).isEqualTo(LocalDate.of(2026, 11, 4));
    }

    @Test
    void naoInternoNaoRecalcula() {
        pronto(LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        assertThat(em("2026-11-02").iniciarSePronto(1L)).isTrue();
        org.mockito.Mockito.verifyNoInteractions(recalculo);
    }

    @Test
    void iniciaQuandoProntoNaData() {
        Estagio e = pronto(LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));

        assertThat(em("2026-11-02").iniciarSePronto(1L)).isTrue();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_CURSO);
        assertThat(e.getInicioEfetivo()).isEqualTo(LocalDate.of(2026, 11, 2));
        verify(historico).registar(e, EventoEstagio.INICIADO, OrigemEstagio.SISTEMA, null, null);
        verify(planoEstagio).formalizar(e);
    }

    @Test
    void naoIniciaComPendencias() {
        Estagio e = pronto(LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        when(documentacaoService.situacao(10L))
                .thenReturn(new SituacaoDocumental(true, false, List.of(), List.of("BI"), List.of()));

        assertThat(em("2026-11-05").iniciarSePronto(1L)).isFalse();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
    }

    @Test
    void naoIniciaSemPlanoDeAtividades() {
        Estagio e = pronto(LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        when(prontidaoPlano.pronto(e)).thenReturn(false);

        assertThat(em("2026-11-05").iniciarSePronto(1L)).isFalse();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
    }

    /** No dia de início, só arranca a partir da hora de entrada (relógio: 16:53 e 16:54 em Luanda). */
    @Test
    void noDiaDeInicioEsperaPelaHoraDeEntrada() {
        Estagio e = pronto(LocalDate.of(2026, 12, 7), LocalDate.of(2027, 11, 16));
        e.setHoraEntrada(java.time.LocalTime.of(16, 54));
        TransicoesEstagio as1653 = new TransicoesEstagio(estagioRepository, documentacaoService, historico, avaliacaoRepository,
                prontidaoPlano, planoEstagio, recalculo, relogio("2026-12-07T15:53:00Z"));
        TransicoesEstagio as1654 = new TransicoesEstagio(estagioRepository, documentacaoService, historico, avaliacaoRepository,
                prontidaoPlano, planoEstagio, recalculo, relogio("2026-12-07T15:54:00Z"));

        assertThat(as1653.iniciarSePronto(1L)).isFalse();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
        assertThat(as1654.iniciarSePronto(1L)).isTrue();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_CURSO);
    }

    /** Depois do dia de início, a hora de entrada já não conta (estágio que ficou pronto atrasado). */
    @Test
    void depoisDoDiaDeInicioNaoEsperaPelaHora() {
        Estagio e = pronto(LocalDate.of(2026, 12, 7), LocalDate.of(2027, 11, 16));
        e.setHoraEntrada(java.time.LocalTime.of(16, 54));
        TransicoesEstagio as0700 = new TransicoesEstagio(estagioRepository, documentacaoService, historico, avaliacaoRepository,
                prontidaoPlano, planoEstagio, recalculo, relogio("2026-12-08T06:00:00Z"));

        assertThat(as0700.iniciarSePronto(1L)).isTrue();
    }

    @Test
    void naoIniciaAntesDaData() {
        Estagio e = pronto(LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));

        assertThat(em("2026-11-01").iniciarSePronto(1L)).isFalse();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
    }

    @Test
    void naoIniciaDepoisDoFim() {
        Estagio e = pronto(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10));

        assertThat(em("2026-11-12").iniciarSePronto(1L)).isFalse();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
    }

    @Test
    void iniciaDepoisDaDataComInicioEfetivoHoje() {
        Estagio e = pronto(LocalDate.of(2026, 11, 1), LocalDate.of(2027, 1, 29));

        em("2026-11-05").iniciarSePronto(1L);

        assertThat(e.getInicioEfetivo()).isEqualTo(LocalDate.of(2026, 11, 5));
    }

    @Test
    void concluiNoDiaSeguinteAoFim() {
        Estagio e = estagioEmCurso(1, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31));
        when(estagioRepository.findByIdParaAtualizar(1L)).thenReturn(Optional.of(e));

        assertThat(em("2026-12-31").concluirSeTerminado(1L)).isFalse();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_CURSO);

        assertThat(em("2027-01-01").concluirSeTerminado(1L)).isTrue();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.CONCLUIDO);
        verify(historico).registar(e, EventoEstagio.CONCLUIDO, OrigemEstagio.SISTEMA, null, null);
    }

    @Test
    void ignoraEstadoErrado() {
        Estagio e = estagioEmCurso(1, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
        e.setEstado(EstadoEstagio.INTERROMPIDO);
        when(estagioRepository.findByIdParaAtualizar(1L)).thenReturn(Optional.of(e));

        assertThat(em("2026-11-05").concluirSeTerminado(1L)).isFalse();
        assertThat(em("2026-11-05").iniciarSePronto(1L)).isFalse();
        verify(historico, never()).registar(any(), any(), any(), any(), any());
    }

    @Test
    void iniciaECriaAvaliacao() {
        Estagio e = pronto(LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        org.mockito.ArgumentCaptor<Avaliacao> captor =
                org.mockito.ArgumentCaptor.forClass(Avaliacao.class);

        em("2026-11-02").iniciarSePronto(1L);

        verify(avaliacaoRepository).save(captor.capture());
        assertThat(captor.getValue().getEstagio()).isSameAs(e);
        assertThat(captor.getValue().getEstado())
                .isEqualTo(EstadoAvaliacao.EM_CURSO);
    }
}
