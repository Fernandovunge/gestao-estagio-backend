package com.insutec.gestao_estagios.shared.validacao;

/** Texto opcional: aparado; vazio passa a {@code null}. */
public final class Texto {

    private Texto() {
    }

    public static String opcional(String valor) {
        if (valor == null) {
            return null;
        }
        String t = valor.trim();
        return t.isEmpty() ? null : t;
    }
}
