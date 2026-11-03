package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.OrigemTransicao;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Mudanças feitas pelo sistema, sem intervenção da empresa: retiradas,
 * encerramentos e expiração das ofertas.
 */
@Component
public class EncerramentoCandidaturas {

    static final String RETIRADA = "Retirada automaticamente: o estudante confirmou outro estágio.";
    static final String EXPIRADA = "Expirada automaticamente: o prazo de resposta terminou.";

    private final CandidaturaRepository candidaturaRepository;
    private final ApplicationEventPublisher eventos;

    public EncerramentoCandidaturas(CandidaturaRepository candidaturaRepository, ApplicationEventPublisher eventos) {
        this.candidaturaRepository = candidaturaRepository;
        this.eventos = eventos;
    }

    /** As outras candidaturas ativas do estudante deixam de ocupar as empresas. */
    @Transactional
    public void retirarOutras(Candidatura confirmada) {
        candidaturaRepository.findByEstudante_IdAndEstadoIn(confirmada.getEstudante().getId(), EstadoCandidatura.ATIVOS)
                .stream()
                .filter(c -> !c.getId().equals(confirmada.getId()))
                .forEach(c -> c.mudarPara(EstadoCandidatura.RETIRADA, "retirar",
                        OrigemTransicao.SISTEMA, null, RETIRADA));
    }

    /** Todas as candidaturas ativas do estudante (ex.: o estágio externo foi aprovado). */
    @Transactional
    public void retirarAtivasDoEstudante(Long estudanteId, String observacao) {
        candidaturaRepository.findByEstudante_IdAndEstadoIn(estudanteId, EstadoCandidatura.ATIVOS)
                .forEach(c -> c.mudarPara(EstadoCandidatura.RETIRADA, "retirar",
                        OrigemTransicao.SISTEMA, null, observacao));
    }

    @Transactional
    public void encerrarAtivasDaVaga(Long vagaId, String observacao) {
        candidaturaRepository.findByVaga_IdAndEstadoIn(vagaId, EstadoCandidatura.ATIVOS)
                .forEach(c -> c.mudarPara(EstadoCandidatura.ENCERRADA, "encerrar",
                        OrigemTransicao.SISTEMA, null, observacao));
    }

    public boolean expirarSeVencida(Candidatura c, Instant agora) {
        if (c.getEstado() != EstadoCandidatura.APROVADA
                || c.getPrazoResposta() == null || !c.getPrazoResposta().isBefore(agora)) {
            return false;
        }
        c.mudarPara(EstadoCandidatura.EXPIRADA, "expirar", OrigemTransicao.SISTEMA, null, EXPIRADA);
        eventos.publishEvent(new CandidaturaMudou(c.getId(), EstadoCandidatura.EXPIRADA, null));
        return true;
    }

    /** Usado pela tarefa agendada. Devolve quantas ofertas expiraram. */
    @Transactional
    public int expirarOfertasVencidas(Instant agora) {
        int expiradas = 0;
        for (Candidatura c : candidaturaRepository.findByEstadoAndPrazoRespostaBefore(EstadoCandidatura.APROVADA, agora)) {
            if (expirarSeVencida(c, agora)) {
                expiradas++;
            }
        }
        return expiradas;
    }

    /**
     * Grava a expiração numa transação própria: quem chama vai lançar um erro
     * (e reverter a sua transação), mas a candidatura deve ficar EXPIRADA.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void expirarEmNovaTransacao(Long candidaturaId) {
        candidaturaRepository.findById(candidaturaId)
                .ifPresent(c -> expirarSeVencida(c, Instant.now()));
    }

    /** Idem, para uma candidatura cuja vaga já está cheia. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void encerrarEmNovaTransacao(Long candidaturaId, String observacao) {
        candidaturaRepository.findById(candidaturaId)
                .filter(c -> c.getEstado().ativa())
                .ifPresent(c -> c.mudarPara(EstadoCandidatura.ENCERRADA, "encerrar",
                        OrigemTransicao.SISTEMA, null, observacao));
    }
}
