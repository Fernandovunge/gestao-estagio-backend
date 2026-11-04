package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.entity.EstadoEmail;
import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class FilaEmailJobTest {

    private static final Instant AGORA = Instant.parse("2026-11-04T10:00:00Z");

    private final NotificacaoRepository repositorio = mock(NotificacaoRepository.class);
    private final EnvioEmail envio = mock(EnvioEmail.class);
    private final ModeloEmail modelo = mock(ModeloEmail.class);
    private FilaEmailJob job;

    @BeforeEach
    void preparar() {
        job = new FilaEmailJob(repositorio, envio, modelo, Clock.fixed(AGORA, ZoneOffset.UTC));
        when(envio.ligado()).thenReturn(true);
        when(modelo.aviso(any())).thenReturn(new Email("a@x.ao", "T", "t", "h"));
    }

    private Notificacao pendente(int tentativas) {
        Notificacao n = new Notificacao();
        n.setId(1L);
        n.setEmailEstado(EstadoEmail.PENDENTE);
        n.setEmailTentativas((short) tentativas);
        n.setEmailProximaTentativa(AGORA);
        when(repositorio.pendentesDeEmail(eq(AGORA), any())).thenReturn(List.of(n));
        return n;
    }

    @Test
    void sucessoMarcaEnviado() {
        Notificacao n = pendente(0);
        when(envio.enviar(any())).thenReturn(true);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.ENVIADO, (short) 0, null);
    }

    @Test
    void primeiraFalhaReagendaUmMinuto() {
        Notificacao n = pendente(0);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.PENDENTE, (short) 1, AGORA.plus(Duration.ofMinutes(1)));
    }

    @Test
    void segundaFalhaCincoMinutos() {
        Notificacao n = pendente(1);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.PENDENTE, (short) 2, AGORA.plus(Duration.ofMinutes(5)));
    }

    @Test
    void terceiraFalhaMarcaFalhou() {
        Notificacao n = pendente(2);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.FALHOU, (short) 3, null);
    }

    @Test
    void pedeNoMaximo20PorRonda() {
        pendente(0);

        job.processar();

        verify(repositorio).pendentesDeEmail(eq(AGORA), argThat(p -> p.getPageSize() == 20));
    }

    @Test
    void naoGravaOAvisoInteiro() {
        pendente(0);
        when(envio.enviar(any())).thenReturn(true);

        job.processar();

        // Gravar a entidade inteira desfaria uma leitura feita durante o envio (lida_em voltava a NULL).
        verify(repositorio, never()).save(any());
    }

    @Test
    void desligadoLimpaAFila() {
        when(envio.ligado()).thenReturn(false);

        job.processar();

        verify(repositorio).descartarPendentes();
        verify(repositorio, never()).pendentesDeEmail(any(), any());
    }

    @Test
    void erroAMontarUmEmailNaoParaOsOutros() {
        Notificacao a = new Notificacao();
        a.setId(1L);
        a.setEmailEstado(EstadoEmail.PENDENTE);
        Notificacao b = new Notificacao();
        b.setId(2L);
        b.setEmailEstado(EstadoEmail.PENDENTE);
        when(repositorio.pendentesDeEmail(eq(AGORA), any())).thenReturn(List.of(a, b));
        when(modelo.aviso(a)).thenThrow(new IllegalStateException("sem destinatário"));
        when(modelo.aviso(b)).thenReturn(new Email("b@x.ao", "T", "t", "h"));
        when(envio.enviar(any())).thenReturn(true);

        job.processar();

        verify(repositorio).registarEmail(eq(1L), eq(EstadoEmail.PENDENTE), eq((short) 1), any());
        verify(repositorio).registarEmail(2L, EstadoEmail.ENVIADO, (short) 0, null);
    }
}
