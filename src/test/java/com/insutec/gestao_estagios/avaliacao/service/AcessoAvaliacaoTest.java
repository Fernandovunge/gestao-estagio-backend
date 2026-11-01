package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcessoAvaliacaoTest {

    @Mock private AcessoEstagio acessoEstagio;
    @Mock private AvaliacaoRepository avaliacaoRepository;

    private final Authentication aluno = autenticacao(10, "ESTUDANTE");

    private Avaliacao avaliacao(Estagio e) {
        Avaliacao a = new Avaliacao();
        a.setId(9L);
        a.setEstagio(e);
        a.setEstado(EstadoAvaliacao.EM_CURSO);
        return a;
    }

    @Test
    void interrompidoDa404() {
        Estagio e = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        e.setEstado(EstadoEstagio.INTERROMPIDO);
        when(acessoEstagio.paraLeitura(1L, aluno)).thenReturn(e);

        assertThatThrownBy(() -> new AcessoAvaliacao(acessoEstagio, avaliacaoRepository).paraLeitura(1L, aluno))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Este estágio não tem avaliação.");
    }

    @Test
    void estagioDeOutroDa404DaAvaliacao() {
        when(acessoEstagio.paraLeitura(1L, aluno)).thenThrow(new RecursoNaoEncontradoException("Estágio não encontrado."));
        assertThatThrownBy(() -> new AcessoAvaliacao(acessoEstagio, avaliacaoRepository).paraLeitura(1L, aluno))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Este estágio não tem avaliação.");
    }

    @Test
    void emCursoExigirConcluido422() {
        Estagio e = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        AcessoAvaliacao acesso = new AcessoAvaliacao(acessoEstagio, avaliacaoRepository);
        assertThatThrownBy(() -> acesso.exigirConcluido(avaliacao(e)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A avaliação só começa quando o estágio terminar.");
    }

    @Test
    void fechadaExigirAberta422() {
        Estagio e = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        Avaliacao a = avaliacao(e);
        a.setEstado(EstadoAvaliacao.FECHADA);
        assertThatThrownBy(() -> new AcessoAvaliacao(acessoEstagio, avaliacaoRepository).exigirAberta(a))
                .isInstanceOf(RegraNegocioException.class).hasMessage("A avaliação está fechada.");
    }

    @Test
    void semAvaliacaoDa404() {
        Estagio e = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        when(acessoEstagio.paraLeitura(1L, aluno)).thenReturn(e);
        when(avaliacaoRepository.findByEstagio_Id(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> new AcessoAvaliacao(acessoEstagio, avaliacaoRepository).paraLeitura(1L, aluno))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Este estágio não tem avaliação.");
    }
}
