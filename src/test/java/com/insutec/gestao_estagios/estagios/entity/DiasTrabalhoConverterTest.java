package com.insutec.gestao_estagios.estagios.entity;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DiasTrabalhoConverterTest {

    private final DiasTrabalhoConverter conversor = new DiasTrabalhoConverter();

    @Test
    void gravaPorOrdemDaSemana() {
        assertThat(conversor.convertToDatabaseColumn(EnumSet.of(DayOfWeek.FRIDAY, DayOfWeek.MONDAY)))
                .isEqualTo("MONDAY,FRIDAY");
    }

    @Test
    void leOConjunto() {
        assertThat(conversor.convertToEntityAttribute("MONDAY,FRIDAY"))
                .containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);
    }

    @Test
    void vazioOuNullLeConjuntoVazio() {
        assertThat(conversor.convertToEntityAttribute(null)).isEmpty();
        assertThat(conversor.convertToEntityAttribute("")).isEmpty();
    }

    @Test
    void conjuntoVazioGravaNull() {
        assertThat(conversor.convertToDatabaseColumn(Set.of())).isNull();
        assertThat(conversor.convertToDatabaseColumn(null)).isNull();
    }
}
