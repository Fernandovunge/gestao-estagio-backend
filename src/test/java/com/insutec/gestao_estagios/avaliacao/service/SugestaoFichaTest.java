package com.insutec.gestao_estagios.avaliacao.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SugestaoFichaTest {

    private static final List<Integer> ESCALOES = List.of(95, 85, 75, 60);

    @Test
    void limitesDosEscaloes() {
        assertThat(SugestaoFicha.de(100.0, ESCALOES)).isEqualTo(5);
        assertThat(SugestaoFicha.de(95.0, ESCALOES)).isEqualTo(5);
        assertThat(SugestaoFicha.de(94.9, ESCALOES)).isEqualTo(4);
        assertThat(SugestaoFicha.de(85.0, ESCALOES)).isEqualTo(4);
        assertThat(SugestaoFicha.de(84.9, ESCALOES)).isEqualTo(3);
        assertThat(SugestaoFicha.de(75.0, ESCALOES)).isEqualTo(3);
        assertThat(SugestaoFicha.de(60.0, ESCALOES)).isEqualTo(2);
        assertThat(SugestaoFicha.de(59.9, ESCALOES)).isEqualTo(1);
        assertThat(SugestaoFicha.de(0.0, ESCALOES)).isEqualTo(1);
    }

    @Test
    void semDadosNull() {
        assertThat(SugestaoFicha.de(null, ESCALOES)).isNull();
    }
}
