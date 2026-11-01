package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class PrazosTest {

    private final AvaliacaoProperties p = new AvaliacaoProperties();

    @Test
    void fichaSeteDiasDepoisDoFim() {
        assertThat(Prazos.ficha(LocalDate.of(2027, 1, 29), p)).isEqualTo(LocalDate.of(2027, 2, 5));
    }

    @Test
    void relatorioQuinzeDias() {
        assertThat(Prazos.relatorio(LocalDate.of(2027, 1, 29), p)).isEqualTo(LocalDate.of(2027, 2, 13));
    }

    @Test
    void intercalarAoMeioMaisSete() {
        p.setRelatorioIntercalar(true);
        assertThat(Prazos.intercalar(LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29), p))
                .isEqualTo(LocalDate.of(2026, 12, 23));
    }

    @Test
    void intercalarDesligadoNull() {
        assertThat(Prazos.intercalar(LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29), p)).isNull();
    }

    @Test
    void passouSoDepoisDoFimDoDiaEmLuanda() {
        LocalDate prazo = LocalDate.of(2026, 11, 20);
        assertThat(Prazos.passou(prazo, Instant.parse("2026-11-20T22:59:00Z"))).isFalse();
        assertThat(Prazos.passou(prazo, Instant.parse("2026-11-20T23:00:00Z"))).isTrue();
    }
}
