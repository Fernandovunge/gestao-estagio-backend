package com.insutec.gestao_estagios.seguranca.limite;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LimitadorPorIpTest {

    /** Relógio que se pode avançar à mão. */
    static class RelogioMovel extends Clock {
        Instant agora = Instant.parse("2026-10-29T10:00:00Z");
        void avancar(long segundos) { agora = agora.plus(Duration.ofSeconds(segundos)); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }

    private final RelogioMovel relogio = new RelogioMovel();
    private final LimitadorPorIp limitador = new LimitadorPorIp(relogio, 20);

    private void gastar(String chave, int vezes) {
        for (int i = 0; i < vezes; i++) {
            assertThat(limitador.tentar(chave).permitido()).isTrue();
        }
    }

    @Test
    void vintePermitidosVigesimoPrimeiroRecusado() {
        gastar("a|/login", 20);

        LimitadorPorIp.Resultado r21 = limitador.tentar("a|/login");
        assertThat(r21.permitido()).isFalse();
        assertThat(r21.segundosEspera()).isEqualTo(60);
        assertThat(r21.primeiraRecusa()).isTrue();

        assertThat(limitador.tentar("a|/login").primeiraRecusa()).isFalse();
    }

    @Test
    void esperaDiminuiComOTempo() {
        gastar("a|/login", 20);
        relogio.avancar(45);

        assertThat(limitador.tentar("a|/login").segundosEspera()).isEqualTo(15);
    }

    @Test
    void janelaNovaDepoisDe60s() {
        gastar("a|/login", 20);
        relogio.avancar(60);

        assertThat(limitador.tentar("a|/login").permitido()).isTrue();
    }

    @Test
    void chavesSeparadas() {
        gastar("a|/login", 20);

        assertThat(limitador.tentar("b|/login").permitido()).isTrue();
        assertThat(limitador.tentar("a|/alterar").permitido()).isTrue();
    }

    @Test
    void limpaJanelasExpiradas() {
        gastar("a|/login", 3);
        gastar("b|/login", 3);
        relogio.avancar(120);

        limitador.tentar("c|/login");

        assertThat(limitador.tamanho()).isEqualTo(1);
    }
}
