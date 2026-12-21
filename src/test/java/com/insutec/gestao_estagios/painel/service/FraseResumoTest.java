package com.insutec.gestao_estagios.painel.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FraseResumoTest {

    @Test
    void diferencaPositivaEMeta() {
        String frase = FraseResumo.montar(new FraseResumo.Dados(104, 180, 12L, 80, null, null, 0));
        assertThat(frase).isEqualTo("Mais 12 estudantes com estágio do que no ano passado, na mesma data. "
                + "Faltam 40 estudantes para a meta de 80%.");
    }

    @Test
    void diferencaNegativa() {
        String frase = FraseResumo.montar(new FraseResumo.Dados(10, 20, -3L, null, null, null, 0));
        assertThat(frase).isEqualTo("Menos 3 estudantes com estágio do que no ano passado, na mesma data.");
    }

    @Test
    void diferencaZero() {
        String frase = FraseResumo.montar(new FraseResumo.Dados(10, 20, 0L, null, null, null, 0));
        assertThat(frase).isEqualTo("O mesmo número de estudantes com estágio do que no ano passado.");
    }

    @Test
    void cursoAtencaoESemOrientador() {
        String frase = FraseResumo.montar(new FraseResumo.Dados(10, 20, null, null, "Engenharia de Redes", 50, 4));
        assertThat(frase).isEqualTo("Atenção a Engenharia de Redes: 50% com estágio. 4 estágios sem orientador.");
    }

    @Test
    void nadaAplica() {
        assertThat(FraseResumo.montar(new FraseResumo.Dados(14, 23, null, null, null, null, 0)))
                .isEqualTo("14 de 23 estudantes já têm estágio.");
    }

    @Test
    void umSemOrientador() {
        assertThat(FraseResumo.montar(new FraseResumo.Dados(14, 23, null, null, null, null, 1)))
                .isEqualTo("1 estágio sem orientador.");
    }

    @Test
    void metaAtingida() {
        assertThat(FraseResumo.montar(new FraseResumo.Dados(18, 20, null, 80, null, null, 0)))
                .isEqualTo("18 de 20 estudantes já têm estágio.");
    }

    @Test
    void noMaximoDuasFrases() {
        assertThat(FraseResumo.montar(new FraseResumo.Dados(10, 20, 1L, 80, "Direito", 20, 3)))
                .isEqualTo("Mais 1 estudante com estágio do que no ano passado, na mesma data. "
                        + "Faltam 6 estudantes para a meta de 80%.");
    }

    @Test
    void cursoAtencao_oMaisBaixoQueFica15PontosAbaixo() {
        List<FraseResumo.CursoTaxa> cursos = List.of(
                new FraseResumo.CursoTaxa("Informática", 8, 10),
                new FraseResumo.CursoTaxa("Redes", 3, 10),
                new FraseResumo.CursoTaxa("Gestão", 1, 10),
                new FraseResumo.CursoTaxa("Vazio", 0, 0));
        assertThat(FraseResumo.cursoAtencao(cursos, 60.0)).contains(new FraseResumo.CursoAtencao("Gestão", 10));
    }

    @Test
    void cursoAtencao_nenhumAbaixo() {
        List<FraseResumo.CursoTaxa> cursos = List.of(
                new FraseResumo.CursoTaxa("Informática", 6, 10),
                new FraseResumo.CursoTaxa("Redes", 5, 10),
                new FraseResumo.CursoTaxa("Vazio", 0, 0));
        assertThat(FraseResumo.cursoAtencao(cursos, 60.0)).isEmpty();
    }
}
