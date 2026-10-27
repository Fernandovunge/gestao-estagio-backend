package com.insutec.gestao_estagios.competencias;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Evita duplicados no catálogo: "Spring  Boot", "spring boot" e
 * "Comunicação"/"comunicacao" contam como a mesma competência.
 */
public final class NormalizadorCompetencia {

    private NormalizadorCompetencia() {
    }

    public static String chave(String nome) {
        String semAcentos = Normalizer.normalize(nomeVisivel(nome), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return semAcentos.toLowerCase(Locale.ROOT);
    }

    public static String nomeVisivel(String nome) {
        return nome.trim().replaceAll("\\s+", " ");
    }
}
