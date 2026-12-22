package com.insutec.gestao_estagios.shared.pesquisa;

/**
 * O termo de uma pesquisa para um {@code like ... escape '\'}: em minúsculas, entre {@code %}, e com {@code %}, {@code _}
 * e {@code \} escritos pela pessoa tratados como letras (não como «qualquer coisa»).
 */
public final class Pesquisa {

    private Pesquisa() {
    }

    /** "  Ana_1 " → "%ana\_1%"; vazio → null. */
    public static String like(String termo) {
        if (termo == null || termo.isBlank()) {
            return null;
        }
        String t = termo.trim().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + t + "%";
    }
}
