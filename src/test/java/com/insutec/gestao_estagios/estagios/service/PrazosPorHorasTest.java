package com.insutec.gestao_estagios.estagios.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static java.time.DayOfWeek.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Prazos dos módulos pelas horas e pelo horário (spec 2026-11-23, secção 3). */
class PrazosPorHorasTest {

    private static final Set<DayOfWeek> SEMANA = EnumSet.of(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY);
    private static final LocalDate SEGUNDA = LocalDate.of(2027, 2, 1);

    private static List<BigDecimal> h(double... v) {
        return java.util.Arrays.stream(v).mapToObj(BigDecimal::valueOf).toList();
    }

    private static LocalDate d(int dia) {
        return LocalDate.of(2027, 2, dia);
    }

    @Test
    void exemploDaSpec() {
        var j = PrazosPorHoras.modulos(SEGUNDA, SEMANA, BigDecimal.valueOf(6), Set.of(), h(4, 16, 20));
        assertThat(j).extracting(PrazosPorHoras.Janela::prazo).containsExactly(d(1), d(4), d(9));
        assertThat(j).extracting(PrazosPorHoras.Janela::inicio).containsExactly(d(1), d(1), d(4));
    }

    @Test
    void planoEisiCompleto() {
        var j = PrazosPorHoras.modulos(SEGUNDA, SEMANA, BigDecimal.valueOf(6), Set.of(), h(4, 16, 20, 16, 12, 8, 4));
        assertThat(j.getLast().prazo()).isEqualTo(d(18));
        assertThat(PrazosPorHoras.diaEmQueCompleta(SEGUNDA, SEMANA, BigDecimal.valueOf(6), Set.of(), BigDecimal.valueOf(80)))
                .isEqualTo(d(18));
    }

    @Test
    void feriadoEmpurra() {
        var j = PrazosPorHoras.modulos(SEGUNDA, SEMANA, BigDecimal.valueOf(6), Set.of(d(3)), h(4, 16));
        assertThat(j.get(1).prazo()).isEqualTo(d(5));
    }

    @Test
    void horasFracionadas() {
        BigDecimal porDia = PrazosPorHoras.horasPorDia(LocalTime.of(8, 0), LocalTime.of(16, 30), 60);
        assertThat(porDia).isEqualByComparingTo("7.5");
        var j = PrazosPorHoras.modulos(SEGUNDA, SEMANA, porDia, Set.of(), h(4, 16));
        assertThat(j).extracting(PrazosPorHoras.Janela::prazo).containsExactly(d(1), d(3));
    }

    @Test
    void horasPorDiaComoNoRestoDoSistema() {
        // Como CalculoHoras: a pausa só se desconta acima de 6 h.
        assertThat(PrazosPorHoras.horasPorDia(LocalTime.of(8, 0), LocalTime.of(13, 0), 60)).isEqualByComparingTo("5");
        assertThat(PrazosPorHoras.horasPorDia(LocalTime.of(8, 0), LocalTime.of(15, 0), 60)).isEqualByComparingTo("6");
    }

    @Test
    void semDiasDeTrabalhoNoFimDeSemana() {
        var j = PrazosPorHoras.modulos(d(6), SEMANA, BigDecimal.valueOf(6), Set.of(), h(4));
        assertThat(j.getFirst().prazo()).isEqualTo(d(8));
    }

    @Test
    void semHorasPorDiaFalha() {
        assertThatThrownBy(() -> PrazosPorHoras.modulos(SEGUNDA, SEMANA, BigDecimal.ZERO, Set.of(), h(4)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
