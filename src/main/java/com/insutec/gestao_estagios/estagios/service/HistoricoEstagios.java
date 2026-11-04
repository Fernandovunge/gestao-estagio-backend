package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.eventos.EstagioRegistado;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.HistoricoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.repository.HistoricoEstagioRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/** Escreve uma linha no histórico do estágio e anuncia-a (avisos da Fase 6). */
@Component
public class HistoricoEstagios {

    private final HistoricoEstagioRepository repositorio;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    public HistoricoEstagios(HistoricoEstagioRepository repositorio, Clock relogio, ApplicationEventPublisher eventos) {
        this.repositorio = repositorio;
        this.relogio = relogio;
        this.eventos = eventos;
    }

    /** autor null = sistema. */
    public void registar(Estagio estagio, EventoEstagio evento, OrigemEstagio origem, Usuario autor, String detalhe) {
        HistoricoEstagio h = new HistoricoEstagio();
        h.setEstagio(estagio);
        h.setEvento(evento);
        h.setOrigem(origem);
        h.setAutor(autor);
        h.setDetalhe(detalhe);
        h.setCriadoEm(Instant.now(relogio));
        repositorio.save(h);
        eventos.publishEvent(new EstagioRegistado(estagio.getId(), evento, autor == null ? null : autor.getId(), detalhe));
    }
}
