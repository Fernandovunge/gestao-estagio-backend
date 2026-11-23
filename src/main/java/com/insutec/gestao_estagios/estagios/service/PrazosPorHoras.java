package com.insutec.gestao_estagios.estagios.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Prazos dos módulos do plano do curso pelas horas e pelo horário (spec 2026-11-23, secção 3). Sem acesso à base.
 * Contam os dias de trabalho a partir do início (inclusive), sem os feriados; o prazo de um módulo é o dia em que as
 * horas acumuladas chegam ao fim dele e o seu início é o dia em que começa a hora seguinte à do módulo anterior.
 */
public final class PrazosPorHoras {

    /** Primeiro e último dia de trabalho previstos para um módulo. */
    public record Janela(LocalDate inicio, LocalDate prazo) {
    }

    private PrazosPorHoras() {
    }

    public static List<Janela> modulos(LocalDate inicio, Set<DayOfWeek> dias, BigDecimal horasPorDia, Set<LocalDate> feriados,
                                       List<BigDecimal> horasModulos) {
        exigir(dias, horasPorDia);
        List<Janela> janelas = new ArrayList<>();
        BigDecimal acumulado = BigDecimal.ZERO;
        for (BigDecimal horas : horasModulos) {
            int primeiro = acumulado.divide(horasPorDia, 0, RoundingMode.FLOOR).intValueExact() + 1;
            acumulado = acumulado.add(horas);
            int ultimo = Math.max(1, acumulado.divide(horasPorDia, 0, RoundingMode.CEILING).intValueExact());
            janelas.add(new Janela(dia(inicio, dias, feriados, Math.min(primeiro, ultimo)), dia(inicio, dias, feriados, ultimo)));
        }
        return janelas;
    }

    public static LocalDate diaEmQueCompleta(LocalDate inicio, Set<DayOfWeek> dias, BigDecimal horasPorDia, Set<LocalDate> feriados,
                                             BigDecimal horas) {
        exigir(dias, horasPorDia);
        return dia(inicio, dias, feriados, Math.max(1, horas.divide(horasPorDia, 0, RoundingMode.CEILING).intValueExact()));
    }

    /** As horas de um dia de trabalho: (saída − entrada) − pausa. */
    public static BigDecimal horasPorDia(LocalTime entrada, LocalTime saida, int pausaMinutos) {
        long minutos = Duration.between(entrada, saida).toMinutes() - pausaMinutos;
        return BigDecimal.valueOf(minutos).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    /** O k-ésimo dia que conta (k ≥ 1). */
    private static LocalDate dia(LocalDate inicio, Set<DayOfWeek> dias, Set<LocalDate> feriados, int k) {
        LocalDate d = inicio;
        int contados = 0;
        while (true) {
            if (dias.contains(d.getDayOfWeek()) && !feriados.contains(d) && ++contados == k) {
                return d;
            }
            d = d.plusDays(1);
        }
    }

    private static void exigir(Set<DayOfWeek> dias, BigDecimal horasPorDia) {
        if (horasPorDia == null || horasPorDia.signum() <= 0) {
            throw new IllegalArgumentException("As horas por dia têm de ser positivas.");
        }
        if (dias == null || dias.isEmpty()) {
            throw new IllegalArgumentException("Faltam os dias de trabalho.");
        }
    }
}
