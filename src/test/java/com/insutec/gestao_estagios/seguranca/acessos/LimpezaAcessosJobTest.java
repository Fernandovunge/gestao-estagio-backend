package com.insutec.gestao_estagios.seguranca.acessos;

import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class LimpezaAcessosJobTest {

    @Mock private RegistoAcessosService registoAcessos;

    @Test
    void apagaMaisAntigosQue180Dias() {
        LimpezaAcessosJob job = new LimpezaAcessosJob(registoAcessos, new SegurancaProperties(),
                Clock.fixed(Instant.parse("2026-10-29T03:00:00Z"), ZoneOffset.UTC));

        job.limpar();

        verify(registoAcessos).apagarAnteriores(Instant.parse("2026-05-02T03:00:00Z"));
    }
}
