package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.entity.CriterioRelatorio;
import com.insutec.gestao_estagios.avaliacao.entity.ResultadoAvaliacao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * Nota final = média pesada dos critérios a)–g) e de h) (ficha × 4), com 1
 * casa decimal. Sem ficha, h) sai e os pesos dos outros contam sozinhos.
 */
public final class NotaFinal {

    private NotaFinal() {
    }

    public static BigDecimal calcular(Map<CriterioRelatorio, BigDecimal> aG, BigDecimal h, Map<String, Integer> pesos) {
        BigDecimal soma = BigDecimal.ZERO;
        int totalPesos = 0;
        for (Map.Entry<CriterioRelatorio, BigDecimal> c : aG.entrySet()) {
            int peso = pesos.getOrDefault(c.getKey().name(), 1);
            soma = soma.add(c.getValue().multiply(BigDecimal.valueOf(peso)));
            totalPesos += peso;
        }
        if (h != null) {
            int peso = pesos.getOrDefault("H", 1);
            soma = soma.add(h.multiply(BigDecimal.valueOf(peso)));
            totalPesos += peso;
        }
        if (totalPesos == 0) {
            return null;
        }
        return soma.divide(BigDecimal.valueOf(totalPesos), 1, RoundingMode.HALF_UP);
    }

    public static ResultadoAvaliacao resultado(BigDecimal nota, int notaAprovacao) {
        return nota != null && nota.compareTo(BigDecimal.valueOf(notaAprovacao)) >= 0
                ? ResultadoAvaliacao.APROVADO : ResultadoAvaliacao.REPROVADO;
    }
}
