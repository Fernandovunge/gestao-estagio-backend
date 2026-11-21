package com.insutec.gestao_estagios.shared.validacao;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BiValidadorTest {

    private final BiValidador v = new BiValidador();

    @Test
    void formatoAngolano() {
        assertThat(v.isValid("000000000LA000", null)).isTrue();
        assertThat(v.isValid(" 000000000la000 ", null)).isTrue();
        assertThat(v.isValid(null, null)).isTrue();
        assertThat(v.isValid("", null)).isTrue();
        assertThat(v.isValid("00000000LA000", null)).isFalse();
        assertThat(v.isValid("000000000L0000", null)).isFalse();
        assertThat(v.isValid("ABCDEFGHILA000", null)).isFalse();
    }

    @Test
    void normalizaParaMaiusculasSemEspacos() {
        assertThat(Bi.normalizar(" 000000000la000 ")).isEqualTo("000000000LA000");
        assertThat(Bi.normalizar("  ")).isNull();
        assertThat(Bi.MENSAGEM).isEqualTo("O n.º do BI deve ter 9 dígitos, 2 letras e 3 dígitos (ex.: 000000000LA000).");
    }
}
