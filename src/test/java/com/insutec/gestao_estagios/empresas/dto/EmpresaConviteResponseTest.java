package com.insutec.gestao_estagios.empresas.dto;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class EmpresaConviteResponseTest {

    private final EmpresaConviteResponse r = new EmpresaConviteResponse(
            1L, "Empresa", "rh@x.ao", "http://l/ativar-conta?token=t", Instant.parse("2026-11-06T09:00:00Z"));

    @Test
    void entregueEscondeOLink() {
        assertThat(r.entregue(true).linkAtivacao()).isNull();
        assertThat(r.entregue(true).credenciaisEnviadas()).isTrue();
        assertThat(r.entregue(true).expiraEm()).isEqualTo(r.expiraEm());
    }

    @Test
    void naoEntregueMantemOLink() {
        assertThat(r.entregue(false).linkAtivacao()).isEqualTo("http://l/ativar-conta?token=t");
    }
}
