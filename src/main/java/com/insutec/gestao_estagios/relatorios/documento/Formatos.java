package com.insutec.gestao_estagios.relatorios.documento;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Datas como na pré-visualização dos relatórios: "1 dez. 2026", "7 dez.", "30 nov. 2026, 07:00" (hora de Luanda). */
public final class Formatos {

    public static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");
    private static final String[] MESES = {"jan.", "fev.", "mar.", "abr.", "mai.", "jun.", "jul.", "ago.", "set.", "out.", "nov.", "dez."};
    private static final String[] MESES_LONGOS = {"janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto",
            "setembro", "outubro", "novembro", "dezembro"};

    private static final String[] EXTENSO = {"nenhum", "um", "dois", "três", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez"};

    private Formatos() {
    }

    public static String data(LocalDate d) {
        return d.getDayOfMonth() + " " + MESES[d.getMonthValue() - 1] + " " + d.getYear();
    }

    public static String diaMes(LocalDate d) {
        return d.getDayOfMonth() + " " + MESES[d.getMonthValue() - 1];
    }

    public static String dataHora(Instant i) {
        ZonedDateTime z = i.atZone(LUANDA);
        return data(z.toLocalDate()) + ", " + String.format("%02d:%02d", z.getHour(), z.getMinute());
    }

    /** "23 a 29 nov. 2026", "28 nov. a 4 dez. 2026" ou "28 dez. 2026 a 3 jan. 2027". */
    public static String periodo(LocalDate de, LocalDate ate) {
        if (de.getYear() != ate.getYear()) {
            return data(de) + " a " + data(ate);
        }
        if (de.getMonth() != ate.getMonth()) {
            return diaMes(de) + " a " + data(ate);
        }
        return de.getDayOfMonth() + " a " + data(ate);
    }

    public static String mesLongo(LocalDate d) {
        return MESES_LONGOS[d.getMonthValue() - 1];
    }

    public static LocalDate dia(Instant i) {
        return i.atZone(LUANDA).toLocalDate();
    }

    public static Instant inicio(LocalDate d) {
        return d.atStartOfDay(LUANDA).toInstant();
    }

    /** De zero a dez por extenso (masculino); acima disso, em algarismos. */
    public static String extenso(long n) {
        return n >= 0 && n < EXTENSO.length ? EXTENSO[(int) n] : String.valueOf(n);
    }

    /** "14,1": uma casa decimal com vírgula; "—" sem valor. */
    public static String umaCasa(java.math.BigDecimal v) {
        return v == null ? "—" : v.setScale(1, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }
}
