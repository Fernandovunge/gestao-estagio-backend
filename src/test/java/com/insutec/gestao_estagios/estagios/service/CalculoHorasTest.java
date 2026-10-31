package com.insutec.gestao_estagios.estagios.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class CalculoHorasTest {

    private static Instant as(String hora) {
        return Instant.parse("2026-11-10T" + hora + ":00Z");
    }

    @Test
    void horario8as17ComPausa60Da8() {
        assertThat(CalculoHoras.horasDiarias(LocalTime.of(8, 0), LocalTime.of(17, 0), 60)).isEqualByComparingTo("8.0");
        assertThat(CalculoHoras.horasDiarias(LocalTime.of(8, 0), LocalTime.of(16, 50), 30)).isEqualByComparingTo("8.0");
    }

    @Test
    void horarioDe4hNaoDescontaPausa() {
        // mesma regra do dia marcado: a pausa só se desconta acima de 6 h
        assertThat(CalculoHoras.horasDiarias(LocalTime.of(9, 0), LocalTime.of(13, 0), 60)).isEqualByComparingTo("4.0");
        assertThat(CalculoHoras.horasDiarias(LocalTime.of(8, 0), LocalTime.of(14, 0), 60)).isEqualByComparingTo("6.0");
    }

    @Test
    void diaDe5hNaoDescontaPausa() {
        assertThat(CalculoHoras.horasDoDia(as("08:00"), as("13:00"), 60)).isEqualByComparingTo("5.0");
    }

    @Test
    void diaDe9hDescontaPausa() {
        assertThat(CalculoHoras.horasDoDia(as("08:00"), as("17:10"), 60)).isEqualByComparingTo("8.0");
    }

    @Test
    void semPausaDefinidaNaoDesconta() {
        assertThat(CalculoHoras.horasDoDia(as("08:00"), as("17:10"), null)).isEqualByComparingTo("9.0");
    }

    @Test
    void maximo12() {
        assertThat(CalculoHoras.horasDoDia(as("06:00"), as("23:00"), 60)).isEqualByComparingTo("12.0");
    }

    @Test
    void menosDeMeiaHoraDaZero() {
        assertThat(CalculoHoras.horasDoDia(as("08:00"), as("08:20"), 60)).isEqualByComparingTo("0");
    }
}
