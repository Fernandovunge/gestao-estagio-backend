package com.insutec.gestao_estagios.estagios.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;

/** Horas do horário e horas de um dia marcado (spec da Fase 5, §1–§2). */
public final class CalculoHoras {

    /** A pausa só se desconta em dias com mais de 6 h. */
    private static final Duration DESCONTA_PAUSA_ACIMA = Duration.ofHours(6);
    private static final BigDecimal MAXIMO = BigDecimal.valueOf(12);

    private CalculoHoras() {
    }

    /**
     * Horas diárias do horário: saída − entrada, menos a pausa se passar de 6 h
     * (a mesma regra do dia marcado), arredondado à meia hora para baixo.
     */
    public static BigDecimal horasDiarias(LocalTime entrada, LocalTime saida, int pausaMinutos) {
        Duration d = Duration.between(entrada, saida);
        if (d.compareTo(DESCONTA_PAUSA_ACIMA) > 0) {
            d = d.minusMinutes(pausaMinutos);
        }
        return meiasHoras(Math.max(d.toMinutes(), 0));
    }

    /** Horas de um dia: saída − entrada, menos a pausa se passar de 6 h; meia hora para baixo; máximo 12. */
    public static BigDecimal horasDoDia(Instant entrada, Instant saida, Integer pausaMinutos) {
        Duration d = Duration.between(entrada, saida);
        if (pausaMinutos != null && d.compareTo(DESCONTA_PAUSA_ACIMA) > 0) {
            d = d.minusMinutes(pausaMinutos);
        }
        BigDecimal horas = meiasHoras(Math.max(d.toMinutes(), 0));
        return horas.compareTo(MAXIMO) > 0 ? MAXIMO.setScale(1) : horas;
    }

    private static BigDecimal meiasHoras(long minutos) {
        return BigDecimal.valueOf(minutos / 30).divide(BigDecimal.valueOf(2)).setScale(1);
    }
}
