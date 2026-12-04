package com.insutec.gestao_estagios.vagas.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class VagaEncerradaEmTest {

    @Test
    void encerrarGravaAData() {
        Vaga v = new Vaga();
        v.setEstado(EstadoVaga.PUBLICADA);
        v.aoAtualizar();
        assertThat(v.getEncerradaEm()).isNull();

        Instant antes = Instant.now();
        v.setEstado(EstadoVaga.ENCERRADA);
        v.aoAtualizar();
        assertThat(v.getEncerradaEm()).isBetween(antes, Instant.now());
    }

    @Test
    void naoMudaADataDeUmaVagaJaEncerrada() {
        Vaga v = new Vaga();
        v.setEstado(EstadoVaga.ENCERRADA);
        Instant fixa = Instant.parse("2026-11-20T10:00:00Z");
        v.setEncerradaEm(fixa);
        v.aoAtualizar();
        assertThat(v.getEncerradaEm()).isEqualTo(fixa);
    }
}
