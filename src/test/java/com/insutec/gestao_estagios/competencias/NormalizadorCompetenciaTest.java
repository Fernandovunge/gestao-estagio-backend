package com.insutec.gestao_estagios.competencias;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NormalizadorCompetenciaTest {

    @Test
    void chaveIgnoraEspacosEMaiusculas() {
        assertThat(NormalizadorCompetencia.chave("  Spring   Boot ")).isEqualTo("spring boot");
        assertThat(NormalizadorCompetencia.chave("spring boot")).isEqualTo("spring boot");
    }

    @Test
    void chaveRemoveAcentos() {
        assertThat(NormalizadorCompetencia.chave("Comunicação")).isEqualTo("comunicacao");
    }

    @Test
    void nomeVisivelMantemMaiusculasERemoveEspacosExtra() {
        assertThat(NormalizadorCompetencia.nomeVisivel("  Spring   Boot ")).isEqualTo("Spring Boot");
    }
}
