package com.insutec.gestao_estagios.candidaturas.entity;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.EnumSet;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CandidaturaTest {

    private final Usuario aluno = usuario(10, "aluno@x.ao", "ESTUDANTE");
    private final Usuario empresa = usuario(20, "rh@x.ao", "EMPRESA");

    private Candidatura nova() {
        Estudante estudante = new Estudante(aluno, "INF1");
        estudante.setId(10L);
        return Candidatura.nova(new Vaga(), estudante, "  Quero muito  ", aluno);
    }

    /** Leva a candidatura até ao estado pedido por um caminho válido. */
    static Candidatura em(Candidatura c, EstadoCandidatura estado) {
        switch (estado) {
            case SUBMETIDA -> { }
            case EM_ENTREVISTA -> c.mudarPara(EM_ENTREVISTA, "x", OrigemTransicao.EMPRESA, null, null);
            case APROVADA -> { em(c, EM_ENTREVISTA); c.mudarPara(APROVADA, "x", OrigemTransicao.EMPRESA, null, null); }
            default -> throw new IllegalArgumentException();
        }
        return c;
    }

    @Test
    void novaFicaSubmetidaComHistorico() {
        Candidatura c = nova();

        assertThat(c.getEstado()).isEqualTo(SUBMETIDA);
        assertThat(c.getMensagem()).isEqualTo("Quero muito");
        assertThat(c.getHistorico()).hasSize(1);
        HistoricoCandidatura h = c.getHistorico().get(0);
        assertThat(h.getEstadoAnterior()).isNull();
        assertThat(h.getEstadoNovo()).isEqualTo(SUBMETIDA);
        assertThat(h.getOrigem()).isEqualTo(OrigemTransicao.ESTUDANTE);
        assertThat(h.getAutor()).isSameAs(aluno);
    }

    @ParameterizedTest
    @CsvSource({
            "SUBMETIDA,EM_ENTREVISTA", "SUBMETIDA,NAO_SELECIONADA", "SUBMETIDA,DESISTIU",
            "SUBMETIDA,RETIRADA", "SUBMETIDA,ENCERRADA",
            "EM_ENTREVISTA,APROVADA", "EM_ENTREVISTA,REPROVADA", "EM_ENTREVISTA,DESISTIU",
            "EM_ENTREVISTA,RETIRADA", "EM_ENTREVISTA,ENCERRADA",
            "APROVADA,CONFIRMADA", "APROVADA,RECUSADA", "APROVADA,EXPIRADA",
            "APROVADA,RETIRADA", "APROVADA,ENCERRADA"})
    void transicoesValidas(EstadoCandidatura de, EstadoCandidatura para) {
        Candidatura c = em(nova(), de);
        int linhas = c.getHistorico().size();

        HistoricoCandidatura h = c.mudarPara(para, "mudar", OrigemTransicao.EMPRESA, empresa, "obs");

        assertThat(c.getEstado()).isEqualTo(para);
        assertThat(c.getHistorico()).hasSize(linhas + 1).last().isSameAs(h);
        assertThat(h.getEstadoAnterior()).isEqualTo(de);
        assertThat(h.getObservacao()).isEqualTo("obs");
    }

    @ParameterizedTest
    @CsvSource({"SUBMETIDA,APROVADA", "SUBMETIDA,CONFIRMADA", "SUBMETIDA,REPROVADA",
            "EM_ENTREVISTA,NAO_SELECIONADA", "EM_ENTREVISTA,CONFIRMADA", "APROVADA,DESISTIU"})
    void transicoesInvalidasLancam422(EstadoCandidatura de, EstadoCandidatura para) {
        Candidatura c = em(nova(), de);

        assertThatThrownBy(() -> c.mudarPara(para, "mudar", OrigemTransicao.EMPRESA, empresa, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não é possível mudar uma candidatura no estado " + de + ".");
        assertThat(c.getEstado()).isEqualTo(de);
    }

    @Test
    void estadoFinalNaoMudaMais() {
        Candidatura c = em(nova(), APROVADA);
        c.mudarPara(EXPIRADA, "x", OrigemTransicao.SISTEMA, null, null);

        assertThatThrownBy(() -> c.mudarPara(CONFIRMADA, "confirmar", OrigemTransicao.ESTUDANTE, aluno, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não é possível confirmar uma candidatura no estado EXPIRADA.");
    }

    @Test
    void registarNotaMantemEstado() {
        Candidatura c = em(nova(), EM_ENTREVISTA);

        c.registarNota("Entrevista reagendada.", OrigemTransicao.EMPRESA, empresa);

        HistoricoCandidatura h = c.getHistorico().getLast();
        assertThat(c.getEstado()).isEqualTo(EM_ENTREVISTA);
        assertThat(h.getEstadoAnterior()).isEqualTo(EM_ENTREVISTA);
        assertThat(h.getEstadoNovo()).isEqualTo(EM_ENTREVISTA);
        assertThat(h.getObservacao()).isEqualTo("Entrevista reagendada.");
    }

    @Test
    void ativasSaoSoTres() {
        assertThat(EnumSet.allOf(EstadoCandidatura.class).stream().filter(EstadoCandidatura::ativa))
                .containsExactlyInAnyOrder(SUBMETIDA, EM_ENTREVISTA, APROVADA);
    }
}
