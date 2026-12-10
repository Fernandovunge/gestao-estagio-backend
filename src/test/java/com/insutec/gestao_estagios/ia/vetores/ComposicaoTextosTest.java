package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.estudantes.entity.AreaInteresse;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.entity.EstudanteCompetencia;
import com.insutec.gestao_estagios.estudantes.entity.EstudanteIdioma;
import com.insutec.gestao_estagios.estudantes.entity.NivelIdioma;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.entity.VagaCompetencia;
import org.junit.jupiter.api.Test;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;

class ComposicaoTextosTest {

    private final ComposicaoTextos composicao = new ComposicaoTextos();

    private static Competencia competencia(long id, String nome) {
        Competencia c = new Competencia();
        c.setId(id);
        c.setNome(nome);
        return c;
    }

    private static Curso curso(String nome) {
        Curso c = new Curso();
        c.setId(1L);
        c.setNome(nome);
        return c;
    }

    private static Estudante estudante() {
        Estudante e = new Estudante(usuario(5, "a@x.ao", "ESTUDANTE"), "INF5");
        e.setId(5L);
        return e;
    }

    @Test
    void estudanteCompleto() {
        Estudante e = estudante();
        e.setCurso(curso("Engenharia Informática"));
        e.setResumo("Gosto de backend.");
        e.getCompetencias().add(new EstudanteCompetencia(e, competencia(2, "SQL"), (short) 3));
        e.getCompetencias().add(new EstudanteCompetencia(e, competencia(1, "Java"), (short) 4));
        e.getIdiomas().add(new EstudanteIdioma(e, "Inglês", NivelIdioma.AVANCADO));
        e.setCvTexto("Projeto de gestão de estágios.");
        e.setCvTextoLegivel(true);

        assertThat(composicao.estudante(e)).isEqualTo("""
                Engenharia Informática
                Gosto de backend.
                Competências: Java (nível 4), SQL (nível 3)
                Idiomas: Inglês (avançado)
                Projeto de gestão de estágios.""");
    }

    @Test
    void cvIlegivelNaoEntra() {
        Estudante e = estudante();
        e.setResumo("Resumo.");
        e.setCvTexto("texto antigo");
        e.setCvTextoLegivel(false);
        assertThat(composicao.estudante(e)).isEqualTo("Resumo.");
    }

    @Test
    void estudanteVazio() {
        assertThat(composicao.estudante(estudante())).isEmpty();
    }

    @Test
    void vagaCompleta() {
        Vaga v = new Vaga();
        v.setId(3L);
        v.setTitulo("Estágio Backend");
        v.setDescricao("APIs REST.");
        v.setRequisitos("Finalista.");
        v.setAreaFormacao("Informática");
        v.getCompetencias().add(new VagaCompetencia(v, competencia(1, "Java"), true, (short) 3));
        v.getCompetencias().add(new VagaCompetencia(v, competencia(9, "Docker"), false, (short) 1));

        assertThat(composicao.vaga(v)).isEqualTo("""
                Estágio Backend
                APIs REST.
                Finalista.
                Área: Informática
                Competências: Docker, Java""");
        assertThat(composicao.area(v)).isEqualTo("Informática");
    }

    @Test
    void vagaSemRequisitosNemCompetencias() {
        Vaga v = new Vaga();
        v.setTitulo("Estágio");
        v.setDescricao("Descrição.");
        v.setAreaFormacao("Gestão");
        assertThat(composicao.vaga(v)).isEqualTo("Estágio\nDescrição.\nÁrea: Gestão");
    }

    @Test
    void curso() {
        assertThat(composicao.curso(curso(" Enfermagem "))).isEqualTo("Enfermagem");
    }

    @Test
    void hashSha256() {
        assertThat(ComposicaoTextos.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void textoDoEstudanteNuncaPassaDoLimiteECortaOCv() {
        Estudante e = estudante();
        e.setResumo("Resumo importante.");
        e.setCvTexto("x".repeat(60_000));
        e.setCvTextoLegivel(true);
        String texto = composicao.estudante(e);
        assertThat(texto.codePointCount(0, texto.length())).isEqualTo(ComposicaoTextos.MAX_CARACTERES);
        assertThat(texto).startsWith("Resumo importante.\nxxx");
    }

    @Test
    void textoDaVagaNuncaPassaDoLimite() {
        Vaga v = new Vaga();
        v.setTitulo("Estágio");
        v.setDescricao("é".repeat(60_000));
        v.setAreaFormacao("Gestão");
        String texto = composicao.vaga(v);
        assertThat(texto.codePointCount(0, texto.length())).isLessThanOrEqualTo(ComposicaoTextos.MAX_CARACTERES);
        assertThat(texto).startsWith("Estágio\n");
    }

    @Test
    void interessesSaoOsNomesOrdenados() {
        Estudante e = estudante();
        assertThat(composicao.interesses(e)).isEmpty();
        e.getAreasInteresse().add(new AreaInteresse(2L, "Economia"));
        e.getAreasInteresse().add(new AreaInteresse(1L, "Direito"));
        assertThat(composicao.interesses(e)).isEqualTo("Direito\nEconomia");
    }
}
