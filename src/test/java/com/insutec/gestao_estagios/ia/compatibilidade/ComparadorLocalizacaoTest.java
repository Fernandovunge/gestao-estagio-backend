package com.insutec.gestao_estagios.ia.compatibilidade;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ComparadorLocalizacaoTest {

    private final ComparadorLocalizacao comparador = new ComparadorLocalizacao(List.of("angola"));

    @Test
    void cidadeContidaNaMorada() {
        assertThat(comparador.coincidem("Luanda", "Patrice Lumumba, Luanda, Angola")).isTrue();
    }

    @Test
    void paisIgnorado() {
        assertThat(comparador.coincidem("Benguela, Angola", "Luanda, Angola")).isFalse();
    }

    @Test
    void ignoraAcentosEMaiusculas() {
        assertThat(comparador.coincidem("Huíla", "HUILA")).isTrue();
    }

    @Test
    void nuloOuVazioNaoCoincide() {
        assertThat(comparador.coincidem(null, "Luanda")).isFalse();
        assertThat(comparador.coincidem("Luanda", null)).isFalse();
        assertThat(comparador.coincidem("Angola", "Angola")).isFalse();
    }
}
