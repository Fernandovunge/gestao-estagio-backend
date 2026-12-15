package com.insutec.gestao_estagios.seguranca.bloqueio;

import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProtecaoLoginTest {

    private static final Instant AGORA = Instant.parse("2026-10-29T10:00:00Z");
    private static final String ID = "coord@insutec.ao";

    @Mock private RepositorioTentativas repositorio;

    private ProtecaoLogin protecao;

    @BeforeEach
    void preparar() {
        protecao = new ProtecaoLogin(repositorio, new SegurancaProperties(),
                Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void quintaFalhaAtivaBloqueioDe15Minutos() {
        when(repositorio.registarFalha(eq(ID), any(), any())).thenReturn(5);

        assertThat(protecao.registarFalha(ID))
                .contains(new Suspensao(Instant.parse("2026-10-29T10:15:00Z"), 900));
        verify(repositorio).bloquear(ID, Instant.parse("2026-10-29T10:15:00Z"));
    }

    @Test
    void quartaFalhaNaoBloqueia() {
        when(repositorio.registarFalha(eq(ID), any(), any())).thenReturn(4);

        assertThat(protecao.registarFalha(ID)).isEmpty();
        verify(repositorio, never()).bloquear(anyString(), any());
    }

    @Test
    void falhaPassaJanelaDeRecomeco() {
        when(repositorio.registarFalha(eq(ID), any(), any())).thenReturn(1);

        protecao.registarFalha(ID);

        verify(repositorio).registarFalha(ID, AGORA, Instant.parse("2026-10-29T09:45:00Z"));
    }

    @Test
    void apagaTentativasJaSemEfeito() {
        protecao.apagarSemEfeito();

        // Falhas com mais de 15 min já não contam; bloqueios acabados também não.
        verify(repositorio).apagarSemEfeito(Instant.parse("2026-10-29T09:45:00Z"), AGORA);
    }

    @Test
    void suspensoSoAntesDoFimEComOsSegundosQueFaltam() {
        when(repositorio.bloqueadoAte(ID))
                .thenReturn(Optional.of(Instant.parse("2026-10-29T10:05:00Z")))
                .thenReturn(Optional.of(Instant.parse("2026-10-29T09:59:00Z")))
                .thenReturn(Optional.empty());

        assertThat(protecao.suspensao(ID)).contains(new Suspensao(Instant.parse("2026-10-29T10:05:00Z"), 300));
        assertThat(protecao.suspensao(ID)).isEmpty();
        assertThat(protecao.suspensao(ID)).isEmpty();
    }

    @Test
    void segundosQueFaltamArredondamParaCima() {
        when(repositorio.bloqueadoAte(ID)).thenReturn(Optional.of(Instant.parse("2026-10-29T10:00:00.200Z")));

        assertThat(protecao.suspensao(ID)).contains(new Suspensao(Instant.parse("2026-10-29T10:00:00.200Z"), 1));
    }
}
