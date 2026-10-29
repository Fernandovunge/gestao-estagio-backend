package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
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

    @Test
    void erroNumNaoTravaOsOutros() {
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_PREPARACAO)).thenReturn(List.of(1L, 2L));
        when(estagioRepository.idsPorEstado(EstadoEstagio.EM_CURSO)).thenReturn(List.of(3L, 4L));
        when(transicoes.iniciarSePronto(1L)).thenThrow(new IllegalStateException("falhou"));
        when(transicoes.concluirSeTerminado(3L)).thenThrow(new IllegalStateException("falhou"));

        new TransicoesEstagioJob(estagioRepository, transicoes).executar();

        verify(transicoes).iniciarSePronto(2L);
        verify(transicoes).concluirSeTerminado(4L);
    }
}
