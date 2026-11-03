package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.eventos.AvaliacaoRegistada;
import com.insutec.gestao_estagios.avaliacao.repository.HistoricoAvaliacaoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class HistoricoAvaliacoesTest {

    @Test
    void registarPublicaEvento() {
        ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
        HistoricoAvaliacoes historico = new HistoricoAvaliacoes(mock(HistoricoAvaliacaoRepository.class),
                Clock.fixed(Instant.parse("2026-11-04T10:00:00Z"), ZoneOffset.UTC), eventos);
        Avaliacao a = new Avaliacao();
        ReflectionTestUtils.setField(a, "id", 9L);

        historico.registar(a, "FECHADA", usuario(30, "ori@x.ao", "ORIENTADOR"), "Nota 15");

        verify(eventos).publishEvent(new AvaliacaoRegistada(9L, "FECHADA", 30L, "Nota 15"));
    }
}
