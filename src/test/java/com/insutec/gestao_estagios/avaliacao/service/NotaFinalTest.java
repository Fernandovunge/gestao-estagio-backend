package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.entity.CriterioRelatorio;
import com.insutec.gestao_estagios.avaliacao.entity.ResultadoAvaliacao;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NotaFinalTest {

    private final Map<String, Integer> pesosIguais = new AvaliacaoProperties().getPesos();

    private static Map<CriterioRelatorio, BigDecimal> todos(String nota) {
        Map<CriterioRelatorio, BigDecimal> m = new EnumMap<>(CriterioRelatorio.class);
        for (CriterioRelatorio c : CriterioRelatorio.values()) {
            m.put(c, new BigDecimal(nota));
        }
        return m;
    }

    @Test
    void mediaDosOitoComPesosIguais() {
        // A–G = 14, H = ficha 4,0 × 4 = 16 → (7×14 + 16) / 8 = 14,25 → 14,3
        assertThat(NotaFinal.calcular(todos("14"), new BigDecimal("16"), pesosIguais)).isEqualByComparingTo("14.3");
    }

    @Test
    void semFichaReajustaPesos() {
        assertThat(NotaFinal.calcular(todos("14"), null, pesosIguais)).isEqualByComparingTo("14.0");
    }

    @Test
    void pesosDiferentes() {
        Map<String, Integer> pesos = new HashMap<>(pesosIguais);
        pesos.put("H", 3); // h vale 3: (7×10 + 3×20) / 10 = 13,0
        assertThat(NotaFinal.calcular(todos("10"), new BigDecimal("20"), pesos)).isEqualByComparingTo("13.0");
    }

    @Test
    void arredondaMeioParaCima() {
        Map<CriterioRelatorio, BigDecimal> m = todos("12");
        m.put(CriterioRelatorio.A, new BigDecimal("12.5")); // (12,5 + 6×12 + 12) / 8 = 12,0625 → 12,1
        assertThat(NotaFinal.calcular(m, new BigDecimal("12"), pesosIguais)).isEqualByComparingTo("12.1");
    }

    @Test
    void noveVirgulaNoventaECincoAprova() {
        Map<CriterioRelatorio, BigDecimal> m = todos("10");
        m.put(CriterioRelatorio.A, new BigDecimal("9.5")); // (9,5 + 6×10) / 7 = 9,928… → 9,9
        BigDecimal nota = NotaFinal.calcular(m, null, pesosIguais);
        assertThat(nota).isEqualByComparingTo("9.9");
        assertThat(NotaFinal.resultado(nota, 10)).isEqualTo(ResultadoAvaliacao.REPROVADO);
        assertThat(NotaFinal.resultado(new BigDecimal("10.0"), 10)).isEqualTo(ResultadoAvaliacao.APROVADO);
    }
}
