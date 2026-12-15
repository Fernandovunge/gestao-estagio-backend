package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.CenarioEstagio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransicoesEstagioJobTest {

    @Mock private EstagioRepository estagioRepository;
    @Mock private TransicoesEstagio transicoes;
    @Mock private PrazosAtividades prazos;
    @Mock private FalhasService falhas;

    /** 16:54 em Luanda, 7 de dezembro. */
    private TransicoesEstagioJob job() {
        return new TransicoesEstagioJob(estagioRepository, transicoes, prazos, falhas,
                CenarioEstagio.relogio("2026-12-07T15:54:00Z"));
    }

    /** A volta de cada minuto só toca nos estágios que começam hoje: sem conclusões nem prazos. */
    @Test
    void voltaDeCadaMinutoSoIniciaOsQueComecamHoje() {
        when(estagioRepository.idsEmPreparacaoComInicioEm(java.time.LocalDate.of(2026, 12, 7))).thenReturn(List.of(812L));

        job().iniciarOsDeHoje();

        verify(transicoes).iniciarSePronto(812L);
        org.mockito.Mockito.verify(estagioRepository, org.mockito.Mockito.never()).idsPorEstado(org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verifyNoInteractions(prazos);
        org.mockito.Mockito.verify(transicoes, org.mockito.Mockito.never()).concluirSeTerminado(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void voltaDeCadaMinutoRegistaFalhaSemTravarOsOutros() {
        when(estagioRepository.idsEmPreparacaoComInicioEm(java.time.LocalDate.of(2026, 12, 7))).thenReturn(List.of(1L, 2L));
        when(transicoes.iniciarSePronto(1L)).thenThrow(new IllegalStateException("falhou"));

        job().iniciarOsDeHoje();

        verify(transicoes).iniciarSePronto(2L);
        verify(falhas).registar(TipoFalha.ESTAGIO_TRANSICAO, "estagio:1", "Início automático do estágio #1", "falhou");
    }

    @Test
    void erroNumNaoTravaOsOutros() {
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_PREPARACAO)).thenReturn(List.of(1L, 2L));
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_CURSO)).thenReturn(List.of(3L, 4L));
        when(transicoes.iniciarSePronto(1L)).thenThrow(new IllegalStateException("falhou"));
        when(transicoes.concluirSeTerminado(3L)).thenThrow(new IllegalStateException("falhou"));

        job().executar();

        verify(transicoes).iniciarSePronto(2L);
        verify(transicoes).concluirSeTerminado(4L);
    }

    @Test
    void prazosDasAtividadesCorremDepoisDasTransicoes() {
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_PREPARACAO)).thenReturn(List.of(1L));
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_CURSO)).thenReturn(List.of());

        job().executar();

        var ordem = org.mockito.Mockito.inOrder(transicoes, prazos);
        ordem.verify(transicoes).iniciarSePronto(1L);
        ordem.verify(prazos).processar();
    }

    @Test
    void falhaNosPrazosNaoRebentaOJob() {
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_PREPARACAO)).thenReturn(List.of(1L));
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_CURSO)).thenReturn(List.of());
        when(prazos.processar()).thenThrow(new IllegalStateException("falhou"));

        org.assertj.core.api.Assertions.assertThatCode(
                () -> job().executar()).doesNotThrowAnyException();
        verify(transicoes).iniciarSePronto(1L);
    }

    @Test
    void transicaoQueFalhaRegistaFalha() {
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_PREPARACAO)).thenReturn(List.of(7L));
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_CURSO)).thenReturn(List.of(8L));
        when(transicoes.iniciarSePronto(7L)).thenThrow(new IllegalStateException("sem orientador"));
        when(transicoes.concluirSeTerminado(8L)).thenThrow(new IllegalStateException("sem nota"));

        job().executar();

        verify(falhas).registar(TipoFalha.ESTAGIO_TRANSICAO, "estagio:7", "Início automático do estágio #7", "sem orientador");
        verify(falhas).registar(TipoFalha.ESTAGIO_TRANSICAO, "estagio:8", "Fim automático do estágio #8", "sem nota");
    }

    @Test
    void prazosQueFalhamPorInteiroRegistam() {
        when(prazos.processar()).thenThrow(new IllegalStateException("base em baixo"));

        job().executar();

        verify(falhas).registar(TipoFalha.ATIVIDADE_PRAZO, "prazos", "Prazos das atividades", "base em baixo");
    }
}
