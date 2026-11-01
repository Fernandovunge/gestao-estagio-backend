package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Prazos da avaliação, calculados a partir das datas do estágio (não ficam guardados). */
public final class Prazos {

    private Prazos() {
    }

    public static LocalDate ficha(LocalDate dataFim, AvaliacaoProperties p) {
        return dataFim.plusDays(p.getPrazoFichaDias());
    }

    public static LocalDate relatorio(LocalDate dataFim, AvaliacaoProperties p) {
        return dataFim.plusDays(p.getPrazoRelatorioDias());
    }

    /** Meio do estágio + 7 dias; null se o relatório intercalar estiver desligado. */
    public static LocalDate intercalar(LocalDate inicio, LocalDate fim, AvaliacaoProperties p) {
        if (!p.isRelatorioIntercalar() || inicio == null || fim == null) {
            return null;
        }
        return inicio.plusDays(ChronoUnit.DAYS.between(inicio, fim) / 2).plusDays(7);
    }

    /** O prazo termina no fim do dia (hora de Luanda). */
    public static boolean passou(LocalDate prazo, Instant agora) {
        return !agora.isBefore(prazo.plusDays(1).atStartOfDay(RegrasVaga.LUANDA).toInstant());
    }
}
