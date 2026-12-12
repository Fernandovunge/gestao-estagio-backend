package com.insutec.gestao_estagios.estudantes.dto;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EstadoCvTest {

    private static Ficheiro ficheiro(long id) {
        Ficheiro f = new Ficheiro();
        f.setId(id);
        return f;
    }

    private static Estudante comCv(long cvId, Long lidoId, Boolean legivel, Boolean pareceCv) {
        Estudante e = new Estudante(null, "INF1");
        e.setCv(ficheiro(cvId));
        e.setCvTextoFicheiro(lidoId == null ? null : ficheiro(lidoId));
        e.setCvTextoLegivel(legivel);
        e.setCvPareceCv(pareceCv);
        return e;
    }

    @Test
    void semCvNaoHaEstado() {
        assertThat(EstadoCv.de(new Estudante(null, "INF1"))).isNull();
    }

    @Test
    void cvAindaNaoLidoEstaAVerificar() {
        assertThat(EstadoCv.de(comCv(9, null, null, null))).isEqualTo(EstadoCv.A_VERIFICAR);
    }

    @Test
    void cvNovoDepoisDeOutroLidoEstaAVerificar() {
        assertThat(EstadoCv.de(comCv(10, 9L, true, true))).isEqualTo(EstadoCv.A_VERIFICAR);
    }

    @Test
    void cvSemTextoSelecionavel() {
        assertThat(EstadoCv.de(comCv(9, 9L, false, null))).isEqualTo(EstadoCv.SEM_TEXTO);
    }

    @Test
    void documentoQueNaoPareceCv() {
        assertThat(EstadoCv.de(comCv(9, 9L, true, false))).isEqualTo(EstadoCv.NAO_PARECE_CV);
    }

    @Test
    void cvQueConta() {
        assertThat(EstadoCv.de(comCv(9, 9L, true, true))).isEqualTo(EstadoCv.CONTA);
    }
}
