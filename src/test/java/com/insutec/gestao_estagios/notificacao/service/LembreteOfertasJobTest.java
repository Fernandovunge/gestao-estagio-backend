package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LembreteOfertasJobTest {

    private static final Instant AGORA = Instant.parse("2026-11-04T10:00:00Z");

    private final CandidaturaRepository candidaturas = mock(CandidaturaRepository.class);
    private final NotificacaoRepository repositorio = mock(NotificacaoRepository.class);
    private final NotificacaoService notificacoes = mock(NotificacaoService.class);
    private final LembreteOfertasJob job = new LembreteOfertasJob(candidaturas, repositorio, notificacoes,
            Clock.fixed(AGORA, ZoneOffset.UTC));

    @BeforeEach
    void preparar() {
        Vaga vaga = new Vaga();
        vaga.setTitulo("Programador Java");
        Estudante estudante = new Estudante(usuario(10, "ana@x.ao", "ESTUDANTE"), "INF10");
        Candidatura c = Candidatura.nova(vaga, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", 1L);
        c.setPrazoResposta(Instant.parse("2026-11-04T22:59:59Z"));
        when(candidaturas.ofertasAExpirar(AGORA, AGORA.plus(Duration.ofHours(24)))).thenReturn(List.of(c));
    }

    @Test
    void lembraUmaVez() {
        when(repositorio.existsByDestinatario_IdAndTipoAndReferencia(10L, TipoNotificacao.OFERTA_A_EXPIRAR,
                "candidatura:1")).thenReturn(false);

        job.lembrar();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Aviso>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificacoes).notificar(captor.capture(), isNull());
        assertThat(captor.getValue()).singleElement().satisfies(a -> {
            assertThat(a.tipo()).isEqualTo(TipoNotificacao.OFERTA_A_EXPIRAR);
            assertThat(a.destinatarioId()).isEqualTo(10L);
            assertThat(a.mensagem()).isEqualTo("A oferta para «Programador Java» expira a 04/11/2026 23:59.");
            assertThat(a.referencia()).isEqualTo("candidatura:1");
        });
    }

    @Test
    void jaLembradaNaoRepete() {
        when(repositorio.existsByDestinatario_IdAndTipoAndReferencia(10L, TipoNotificacao.OFERTA_A_EXPIRAR,
                "candidatura:1")).thenReturn(true);

        job.lembrar();

        verify(notificacoes, never()).notificar(anyList(), any());
    }
}
