package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.function.BiFunction;

/**
 * Obtém a avaliação do estágio verificando quem pede (através do acesso ao
 * estágio). Fora do alcance, ou com o estágio interrompido, responde 404.
 */
@Component
public class AcessoAvaliacao {

    static final String SEM_AVALIACAO = "Este estágio não tem avaliação.";

    private final AcessoEstagio acessoEstagio;
    private final AvaliacaoRepository avaliacaoRepository;

    public AcessoAvaliacao(AcessoEstagio acessoEstagio, AvaliacaoRepository avaliacaoRepository) {
        this.acessoEstagio = acessoEstagio;
        this.avaliacaoRepository = avaliacaoRepository;
    }

    public Avaliacao paraLeitura(Long estagioId, Authentication autor) {
        estagio(estagioId, autor, acessoEstagio::paraLeitura);
        return avaliacaoRepository.findByEstagio_Id(estagioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(SEM_AVALIACAO));
    }

    /** Supervisor; num estágio externo, o orientador (transcreve a ficha assinada). */
    public Avaliacao doAcompanhante(Long estagioId, Authentication autor) {
        return paraEscrita(estagioId, autor, acessoEstagio::doAcompanhante);
    }

    public Avaliacao doEstudante(Long estagioId, Authentication autor) {
        return paraEscrita(estagioId, autor, acessoEstagio::doEstudante);
    }

    public Avaliacao doOrientador(Long estagioId, Authentication autor) {
        return paraEscrita(estagioId, autor, acessoEstagio::doOrientador);
    }

    public Avaliacao daCoordenacao(Long estagioId, Authentication autor) {
        return paraEscrita(estagioId, autor, acessoEstagio::daCoordenacao);
    }

    public void exigirConcluido(Avaliacao a) {
        if (a.getEstagio().getEstado() != EstadoEstagio.CONCLUIDO) {
            throw new RegraNegocioException("A avaliação só começa quando o estágio terminar.");
        }
    }

    public void exigirAberta(Avaliacao a) {
        if (a.getEstado() == EstadoAvaliacao.FECHADA) {
            throw new RegraNegocioException("A avaliação está fechada.");
        }
    }

    private Avaliacao paraEscrita(Long estagioId, Authentication autor,
                                  BiFunction<Long, Authentication, Estagio> acesso) {
        estagio(estagioId, autor, acesso);
        return avaliacaoRepository.findByEstagioIdParaAtualizar(estagioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(SEM_AVALIACAO));
    }

    private static Estagio estagio(Long estagioId, Authentication autor,
                                   BiFunction<Long, Authentication, Estagio> acesso) {
        Estagio e;
        try {
            e = acesso.apply(estagioId, autor);
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException(SEM_AVALIACAO);
        }
        if (e.getEstado() == EstadoEstagio.INTERROMPIDO) {
            throw new RecursoNaoEncontradoException(SEM_AVALIACAO);
        }
        return e;
    }
}
