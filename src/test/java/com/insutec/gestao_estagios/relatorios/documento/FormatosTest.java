package com.insutec.gestao_estagios.relatorios.documento;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FormatosTest {

    @Test
    void numerosEmAlgarismosSoZeroEUmPorExtenso() {
        assertThat(Formatos.extenso(0)).isEqualTo("nenhum");
        assertThat(Formatos.extenso(1)).isEqualTo("um");
        assertThat(Formatos.extenso(2)).isEqualTo("2");
        assertThat(Formatos.extenso(10)).isEqualTo("10");
        assertThat(Formatos.extenso(14)).isEqualTo("14");
    }
}
