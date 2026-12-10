package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ElegibilidadeTest {

    private static Elegibilidade.Resultado estudante(DadosTeste d) {
        return Elegibilidade.avaliar(d.dados(), Leitor.ESTUDANTE);
    }

    @Test
    void semRequisitosEhElegivel() {
        DadosTeste d = new DadosTeste();
        d.cursoId = null;
        d.anoEstudante = null;
        assertThat(estudante(d).elegivel()).isTrue();
        assertThat(estudante(d).motivos()).isEmpty();
    }

    @Test
    void soCursosIndicadosForaDaLista() {
        DadosTeste d = new DadosTeste();
        d.soCursosIndicados = true;
        d.cursosAlvo = Set.of(9L);
        assertThat(estudante(d).elegivel()).isFalse();
        assertThat(estudante(d).motivos()).containsExactly("A vaga só aceita os cursos indicados pela empresa.");
        assertThat(Elegibilidade.avaliar(d.dados(), Leitor.EMPRESA).motivos())
                .containsExactly("A vaga só aceita os cursos indicados; o curso do estudante não está entre eles.");
    }

    @Test
    void soCursosIndicadosDentroDaLista() {
        DadosTeste d = new DadosTeste();
        d.soCursosIndicados = true;
        d.cursosAlvo = Set.of(1L);
        assertThat(estudante(d).elegivel()).isTrue();
    }

    @Test
    void semCursoComCursosExigidos() {
        DadosTeste d = new DadosTeste();
        d.soCursosIndicados = true;
        d.cursosAlvo = Set.of(9L);
        d.cursoId = null;
        assertThat(estudante(d).motivos()).containsExactly("Indique o seu curso no perfil.");
    }

    @Test
    void anoAbaixoDoMinimo() {
        DadosTeste d = new DadosTeste();
        d.anoMinimo = 5;
        d.anoEstudante = 4;
        assertThat(estudante(d).elegivel()).isFalse();
        assertThat(estudante(d).motivos()).containsExactly("A vaga exige o 5.º ano; indicou o 4.º.");
        assertThat(Elegibilidade.avaliar(d.dados(), Leitor.EMPRESA).motivos())
                .containsExactly("A vaga exige o 5.º ano; o estudante está no 4.º.");
    }

    @Test
    void anoIgualAoMinimoEhElegivel() {
        DadosTeste d = new DadosTeste();
        d.anoMinimo = 4;
        assertThat(estudante(d).elegivel()).isTrue();
    }

    @Test
    void anoPorIndicarComMinimo() {
        DadosTeste d = new DadosTeste();
        d.anoMinimo = 3;
        d.anoEstudante = null;
        assertThat(estudante(d).motivos()).containsExactly("Indique o seu ano no perfil.");
    }

    @Test
    void modalidadeExigidaRemotoSemDeslocar() {
        DadosTeste d = new DadosTeste();
        d.modalidadeExigida = true;
        d.disponibilidade = Disponibilidade.REMOTO;
        assertThat(estudante(d).elegivel()).isFalse();
        assertThat(estudante(d).motivos()).containsExactly("A vaga exige trabalho presencial e prefere remoto sem se deslocar.");
    }

    @Test
    void modalidadeExigidaMasAceitaDeslocar() {
        DadosTeste d = new DadosTeste();
        d.modalidadeExigida = true;
        d.disponibilidade = Disponibilidade.REMOTO;
        d.aceitaDeslocar = true;
        assertThat(estudante(d).elegivel()).isTrue();
    }

    @Test
    void competenciaObrigatoriaEmFaltaNaoExclui() {
        DadosTeste d = new DadosTeste().pede(1, "SQL", true, 3);
        assertThat(estudante(d).elegivel()).isTrue();
    }

    @Test
    void variosMotivosPelaOrdem() {
        DadosTeste d = new DadosTeste();
        d.soCursosIndicados = true;
        d.cursosAlvo = Set.of(9L);
        d.anoMinimo = 5;
        d.modalidadeExigida = true;
        d.modalidade = "HIBRIDO";
        d.disponibilidade = Disponibilidade.REMOTO;
        assertThat(estudante(d).motivos()).containsExactly(
                "A vaga só aceita os cursos indicados pela empresa.",
                "A vaga exige o 5.º ano; indicou o 4.º.",
                "A vaga exige trabalho híbrido e prefere remoto sem se deslocar.");
    }
}
