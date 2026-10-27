package com.insutec.gestao_estagios.ia;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IaPropertiesTest {

    @Test
    void ligadaSoComChave() {
        IaProperties p = new IaProperties();
        p.setChave(null);
        assertThat(p.ligada()).isFalse();
        p.setChave("");
        assertThat(p.ligada()).isFalse();
        p.setChave("  ");
        assertThat(p.ligada()).isFalse();
        p.setChave("x");
        assertThat(p.ligada()).isTrue();
    }

    @Test
    void valoresPorOmissao() {
        IaProperties p = new IaProperties();
        assertThat(p.getUrl()).isEqualTo("http://127.0.0.1:8001");
        assertThat(p.getModelo()).isEqualTo("paraphrase-multilingual-MiniLM-L12-v2");
        assertThat(p.getLote()).isEqualTo(20);
        assertThat(p.getMaxTentativas()).isEqualTo(5);
        assertThat(p.getIntervaloMs()).isEqualTo(10_000);
        assertThat(p.getTimeoutSegundos()).isEqualTo(30);
        assertThat(p.getCandidatosRecomendacao()).isEqualTo(100);
        assertThat(p.getSemelhancaMinima()).isEqualTo(0.30);
        assertThat(p.getSemelhancaMaxima()).isEqualTo(0.85);
        assertThat(p.getPesos().getSemantica()).isEqualTo(50);
        assertThat(p.getPesos().getCompetencias()).isEqualTo(30);
        assertThat(p.getPesos().getAcademico()).isEqualTo(10);
        assertThat(p.getPesos().getPreferencias()).isEqualTo(10);
        assertThat(p.getLocalizacaoIgnorar()).containsExactly("angola");
    }
}
