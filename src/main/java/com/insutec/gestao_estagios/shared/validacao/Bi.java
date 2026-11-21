package com.insutec.gestao_estagios.shared.validacao;

import java.util.regex.Pattern;

/** N.º do Bilhete de Identidade angolano: 9 dígitos, 2 letras e 3 dígitos (spec 2026-11-21). */
public final class Bi {

    public static final String MENSAGEM = "O n.º do BI deve ter 9 dígitos, 2 letras e 3 dígitos (ex.: 000000000LA000).";
    static final Pattern FORMATO = Pattern.compile("[0-9]{9}[A-Z]{2}[0-9]{3}");

    private Bi() {
    }

    /** Maiúsculas e sem espaços; vazio dá {@code null}. Não valida (ver {@link BiValidador}). */
    public static String normalizar(String bruto) {
        if (bruto == null || bruto.isBlank()) {
            return null;
        }
        return bruto.replaceAll("\\s", "").toUpperCase(java.util.Locale.ROOT);
    }
}
