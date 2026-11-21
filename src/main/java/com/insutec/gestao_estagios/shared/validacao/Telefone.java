package com.insutec.gestao_estagios.shared.validacao;

import java.util.regex.Pattern;

/** Telefones de Angola: 9 dígitos começados por 9 (móvel) ou 2 (fixo), com +244 opcional (spec 2026-11-21). */
public final class Telefone {

    public static final String MENSAGEM = "O telefone deve ter 9 dígitos e começar por 9 ou 2 (pode ter +244).";
    private static final Pattern NOVE_DIGITOS = Pattern.compile("[29][0-9]{8}");

    private Telefone() {
    }

    private static String digitos(String bruto) {
        String s = bruto.replaceAll("\\s", "");
        return s.startsWith("+244") ? s.substring(4) : s;
    }

    public static boolean valido(String bruto) {
        return bruto == null || bruto.isBlank() || NOVE_DIGITOS.matcher(digitos(bruto)).matches();
    }

    /** {@code null} ou vazio dá {@code null}; um telefone válido sai como {@code +244 XXX XXX XXX}. */
    public static String normalizar(String bruto) {
        if (bruto == null || bruto.isBlank()) {
            return null;
        }
        String d = digitos(bruto);
        if (!NOVE_DIGITOS.matcher(d).matches()) {
            throw new IllegalArgumentException(MENSAGEM);
        }
        return "+244 " + d.substring(0, 3) + " " + d.substring(3, 6) + " " + d.substring(6);
    }
}
