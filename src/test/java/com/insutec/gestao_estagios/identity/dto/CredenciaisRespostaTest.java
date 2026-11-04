package com.insutec.gestao_estagios.identity.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CredenciaisRespostaTest {

    private final ContaCriadaResponse conta =
            new ContaCriadaResponse(1L, "Ana", "a@x.ao", "INSTITUICAO", "Tmp#1", false);

    @Test
    void contaEntregueEscondeASenha() {
        ContaCriadaResponse r = conta.entregue(true);

        assertThat(r.senhaTemporaria()).isNull();
        assertThat(r.credenciaisEnviadas()).isTrue();
        assertThat(r.email()).isEqualTo("a@x.ao");
    }

    @Test
    void contaNaoEntregueMantemASenha() {
        ContaCriadaResponse r = conta.entregue(false);

        assertThat(r.senhaTemporaria()).isEqualTo("Tmp#1");
        assertThat(r.credenciaisEnviadas()).isFalse();
    }

    @Test
    void senhaRepostaEntregueEscondeASenha() {
        SenhaRepostaResponse r = new SenhaRepostaResponse(1L, "Nova#1").entregue(true);

        assertThat(r.senhaTemporaria()).isNull();
        assertThat(r.credenciaisEnviadas()).isTrue();
        assertThat(new SenhaRepostaResponse(1L, "Nova#1").entregue(false).senhaTemporaria()).isEqualTo("Nova#1");
    }
}
