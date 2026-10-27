package com.insutec.gestao_estagios.candidaturas.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ExpiracaoOfertasJobTest {

    @Mock private EncerramentoCandidaturas encerramento;
    @InjectMocks private ExpiracaoOfertasJob job;

    @Test
    void jobChamaExpiracaoComAgora() {
        Instant antes = Instant.now();

        job.executar();

        ArgumentCaptor<Instant> agora = ArgumentCaptor.forClass(Instant.class);
        verify(encerramento).expirarOfertasVencidas(agora.capture());
        assertThat(agora.getValue()).isBetween(antes, Instant.now());
    }
}
