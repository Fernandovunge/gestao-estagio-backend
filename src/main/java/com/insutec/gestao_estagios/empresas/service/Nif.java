package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;

import java.util.Locale;
import java.util.regex.Pattern;

/** NIF de uma empresa: o mesmo formato no registo da empresa e no pedido de estágio externo. */
public final class Nif {

    private static final Pattern NIF_EMPRESA = Pattern.compile("^\\d{10}$");
    private static final Pattern NIF_BI = Pattern.compile("^\\d{9}[A-Z]{2}\\d{3}$");

    private Nif() {
    }

    /** Sem espaços e em maiúsculas (o formato do BI tem letras). */
    public static String normalizar(String nif) {
        if (nif == null || nif.isBlank()) {
            throw new RegraNegocioException("O NIF é obrigatório.");
        }
        return nif.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    /** 10 dígitos (empresa) ou o formato do BI (empresário em nome individual). */
    public static void validar(String nif) {
        boolean valido = NIF_EMPRESA.matcher(nif).matches() || NIF_BI.matcher(nif).matches();
        if (!valido || "999999999".equals(nif)) {
            throw new RegraNegocioException("NIF inválido. Utilize 10 dígitos para uma "
                    + "empresa ou o formato de BI aplicável ao empresário em nome individual.");
        }
    }

    /** Normaliza e valida. */
    public static String de(String nif) {
        String n = normalizar(nif);
        validar(n);
        return n;
    }
}
