package com.insutec.gestao_estagios.estagios.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeoTest {

    @Test
    void luandaMarginalAoAeroporto() {
        int d = Geo.distanciaMetros(-8.8147, 13.2302, -8.8584, 13.2312);
        assertThat(d).isBetween(4800, 4900);
    }

    @Test
    void mesmoPontoZero() {
        assertThat(Geo.distanciaMetros(-8.8147, 13.2302, -8.8147, 13.2302)).isZero();
    }
}
