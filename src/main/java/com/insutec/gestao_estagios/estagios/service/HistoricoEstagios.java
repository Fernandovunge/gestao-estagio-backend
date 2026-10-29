package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.HistoricoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.repository.HistoricoEstagioRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/** Escreve uma linha no histórico do estágio. */
@Component
public class HistoricoEstagios {

    private final HistoricoEstagioRepository repositorio;
    private final Clock relogio;

    public HistoricoEstagios(HistoricoEstagioRepository repositorio, Clock relogio) {
        this.repositorio = repositorio;
        this.relogio = relogio;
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
    }
}
