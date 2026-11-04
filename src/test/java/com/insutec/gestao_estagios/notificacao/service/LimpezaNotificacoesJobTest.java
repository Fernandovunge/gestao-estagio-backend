package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class LimpezaNotificacoesJobTest {

    @Test
    void apagaLidasHaMaisDe90Dias() {
        Instant agora = Instant.parse("2026-11-04T02:30:00Z");
        NotificacaoRepository repositorio = mock(NotificacaoRepository.class);

        new LimpezaNotificacoesJob(repositorio, Clock.fixed(agora, ZoneOffset.UTC)).limpar();

        verify(repositorio).apagarLidasAntesDe(agora.minus(Duration.ofDays(90)));
    }
}
