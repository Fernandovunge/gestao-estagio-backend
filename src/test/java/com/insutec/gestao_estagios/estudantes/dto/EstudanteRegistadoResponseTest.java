package com.insutec.gestao_estagios.estudantes.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EstudanteRegistadoResponseTest {

    private final EstudanteRegistadoResponse r = new EstudanteRegistadoResponse(
            1L, "Rui", "rui@x.ao", "INF1", true, 2L, "Informática", (short) 3, "Tmp#1");

    @Test
    void entregueEscondeASenha() {
        assertThat(r.entregue(true).senhaTemporaria()).isNull();
        assertThat(r.entregue(true).credenciaisEnviadas()).isTrue();
    }

    @Test
    void naoEntregueMantemASenha() {
        assertThat(r.entregue(false).senhaTemporaria()).isEqualTo("Tmp#1");
        assertThat(r.entregue(false).credenciaisEnviadas()).isFalse();
    }
}
