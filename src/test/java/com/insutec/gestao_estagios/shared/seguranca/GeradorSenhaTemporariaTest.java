package com.insutec.gestao_estagios.shared.seguranca;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeradorSenhaTemporariaTest {

    private static final String ALFABETO =
            "ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789#@!?%+=";

    private final GeradorSenhaTemporaria gerador = new GeradorSenhaTemporaria();

    @Test
    void geraDozeCaracteresDoAlfabetoPermitido() {
        for (int i = 0; i < 200; i++) {
            String senha = gerador.gerar();
            assertThat(senha).hasSize(12);
            assertThat(senha.chars()).allMatch(c -> ALFABETO.indexOf(c) >= 0);
        }
    }

    @Test
    void duasSenhasSeguidasSaoDiferentes() {
        assertThat(gerador.gerar()).isNotEqualTo(gerador.gerar());
    }

    @Test
    void milSenhasTodasCumpremAPolitica() {
        PoliticaSenha politica = new PoliticaSenha();
        for (int i = 0; i < 1000; i++) {
            String senha = gerador.gerar();
            assertThat(politica.erro(senha, PoliticaSenha.MINIMO_GESTAO, null, null)).as(senha).isEmpty();
        }
    }
}
