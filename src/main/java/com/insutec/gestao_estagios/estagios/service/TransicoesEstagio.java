package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/** Início e conclusão automáticos de um estágio, cada um na sua transação (spec §8). */
@Component
public class TransicoesEstagio {

    private final EstagioRepository estagioRepository;
    private final DocumentacaoService documentacaoService;
    private final HistoricoEstagios historico;
    private final AvaliacaoRepository avaliacaoRepository;
    private final ProntidaoPlano prontidaoPlano;
    private final PlanoEstagioService planoEstagio;
    private final RecalculoPrazos recalculo;
    private final Clock relogio;

    public TransicoesEstagio(EstagioRepository estagioRepository, DocumentacaoService documentacaoService,
                             HistoricoEstagios historico, AvaliacaoRepository avaliacaoRepository,
                             ProntidaoPlano prontidaoPlano, PlanoEstagioService planoEstagio, RecalculoPrazos recalculo,
                             Clock relogio) {
        this.planoEstagio = planoEstagio;
        this.recalculo = recalculo;
        this.estagioRepository = estagioRepository;
        this.documentacaoService = documentacaoService;
        this.historico = historico;
        this.avaliacaoRepository = avaliacaoRepository;
        this.prontidaoPlano = prontidaoPlano;
        this.relogio = relogio;
    }

    /** Passa a EM_CURSO na data de início (ou depois) se não houver pendências. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean iniciarSePronto(Long id) {
        LocalDate hoje = hoje();
        Estagio e = estagioRepository.findByIdParaAtualizar(id).orElse(null);
        if (e == null || e.getEstado() != EstadoEstagio.EM_PREPARACAO
                || e.getDataInicio() == null || e.getDataInicio().isAfter(hoje)) {
            return false;
        }
        // Período já todo passado: não arranca (concluiria logo, sem nada registado);
        // fica atrasado até a empresa preparar de novo ou a coordenação interromper.
        if (e.getDataFim() != null && e.getDataFim().isBefore(hoje)) {
            return false;
        }
        // No dia de início, arranca à hora de entrada; nos dias seguintes, logo que esteja pronto.
        if (e.getDataInicio().isEqual(hoje) && e.getHoraEntrada() != null
                && LocalTime.now(relogio.withZone(RegrasVaga.LUANDA)).isBefore(e.getHoraEntrada())) {
            return false;
        }
        if (!Pendencias.de(e, documentacaoService.situacao(e.getEstudante().getId()), prontidaoPlano.pronto(e)).isEmpty()) {
            return false;
        }
        // O plano fica formalizado: daqui em diante as alterações pedem justificação (spec 2026-11-16 §4).
        planoEstagio.formalizar(e);
        e.setEstado(EstadoEstagio.EM_CURSO);
        e.setInicioEfetivo(hoje);
        // Interno: os prazos calculados contam a partir do dia em que começa de facto (spec 2026-11-23, secção 2).
        if (e.isInterno()) {
            recalculo.recalcularNoArranque(e);
        }
        historico.registar(e, EventoEstagio.INICIADO, OrigemEstagio.SISTEMA, null, null);
        // Fase 5B: a avaliação nasce com o início (o relatório intercalar é entregue a meio).
        Avaliacao avaliacao = new Avaliacao();
        avaliacao.setEstagio(e);
        avaliacao.setEstado(EstadoAvaliacao.EM_CURSO);
        avaliacao.setCriadaEm(Instant.now(relogio));
        avaliacaoRepository.save(avaliacao);
        return true;
    }

    /** Passa a CONCLUIDO no dia seguinte à data de fim. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean concluirSeTerminado(Long id) {
        Estagio e = estagioRepository.findByIdParaAtualizar(id).orElse(null);
        if (e == null || e.getEstado() != EstadoEstagio.EM_CURSO || !e.getDataFim().isBefore(hoje())) {
            return false;
        }
        e.setEstado(EstadoEstagio.CONCLUIDO);
        historico.registar(e, EventoEstagio.CONCLUIDO, OrigemEstagio.SISTEMA, null, null);
        return true;
    }

    private LocalDate hoje() {
        return LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
    }
}
