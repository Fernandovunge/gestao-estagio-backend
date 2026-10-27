package com.insutec.gestao_estagios.estudantes.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.estudantes.dto.CompletudeResponse;
import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.entity.EstudanteCompetencia;
import com.insutec.gestao_estagios.estudantes.entity.EstudanteIdioma;
import com.insutec.gestao_estagios.estudantes.entity.NivelIdioma;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;

class CalculadoraCompletudeTest {

    private static final SituacaoDocumental SEM_FALTAS =
            new SituacaoDocumental(true, true, List.of(), List.of(), List.of());
    private static final SituacaoDocumental COM_FALTAS =
            new SituacaoDocumental(false, false, List.of("Declaração de frequência"), List.of(), List.of());

    private Estudante estudante;

    @BeforeEach
    void preparar() {
        estudante = new Estudante(usuario(10, "a@x.ao", "ESTUDANTE"), "INF1");
        estudante.setId(10L);
    }

    private void competencias(int quantas) {
        for (int i = 0; i < quantas; i++) {
            Competencia c = new Competencia();
            c.setId((long) i + 1);
            c.setNome("C" + i);
            estudante.getCompetencias().add(new EstudanteCompetencia(estudante, c, (short) 3));
        }
    }

    private void preencherTudo() {
        estudante.setCurso(new Curso());
        estudante.setAnoCurricular((short) 3);
        estudante.setResumo("Gosto de backend.");
        estudante.setLocalizacao("Luanda");
        estudante.setDisponibilidade(Disponibilidade.HIBRIDO);
        competencias(3);
        estudante.getIdiomas().add(new EstudanteIdioma(estudante, "Português", NivelIdioma.NATIVO));
        estudante.setCv(new Ficheiro());
    }

    @Test
    void perfilVazioDaZeroEListaTodosOsNove() {
        CompletudeResponse c = CalculadoraCompletude.calcular(estudante, COM_FALTAS);

        assertThat(c.percentagem()).isZero();
        assertThat(c.emFalta()).containsExactly(
                "Curso", "Ano curricular", "Resumo", "Localização", "Disponibilidade",
                "Pelo menos 3 competências", "Pelo menos 1 idioma", "CV", "Documentos obrigatórios");
    }

    @Test
    void perfilCompletoDaCem() {
        preencherTudo();

        CompletudeResponse c = CalculadoraCompletude.calcular(estudante, SEM_FALTAS);

        assertThat(c.percentagem()).isEqualTo(100);
        assertThat(c.emFalta()).isEmpty();
    }

    @Test
    void cincoDeNoveArredondaPara56() {
        estudante.setCurso(new Curso());
        estudante.setAnoCurricular((short) 2);
        estudante.setResumo("Resumo");
        estudante.setLocalizacao("Luanda");
        // + documentos sem faltas = 5 de 9

        assertThat(CalculadoraCompletude.calcular(estudante, SEM_FALTAS).percentagem()).isEqualTo(56);
    }

    @Test
    void duasCompetenciasNaoContam() {
        competencias(2);

        assertThat(CalculadoraCompletude.calcular(estudante, COM_FALTAS).emFalta())
                .contains("Pelo menos 3 competências");
    }

    @Test
    void resumoSoComEspacosNaoConta() {
        estudante.setResumo("   ");

        assertThat(CalculadoraCompletude.calcular(estudante, COM_FALTAS).emFalta()).contains("Resumo");
    }

    @Test
    void semDocumentosObrigatoriosContaComoCumprido() {
        assertThat(CalculadoraCompletude.calcular(estudante, SEM_FALTAS).emFalta())
                .doesNotContain("Documentos obrigatórios");
    }
}
