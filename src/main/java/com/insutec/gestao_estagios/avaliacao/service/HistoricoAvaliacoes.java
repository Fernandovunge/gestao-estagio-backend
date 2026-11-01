package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.HistoricoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.repository.HistoricoAvaliacaoRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/** Escreve uma linha no histórico da avaliação. */
@Component
public class HistoricoAvaliacoes {

    private final HistoricoAvaliacaoRepository repositorio;
    private final Clock relogio;

    public HistoricoAvaliacoes(HistoricoAvaliacaoRepository repositorio, Clock relogio) {
        this.repositorio = repositorio;
        this.relogio = relogio;
    }

    public void registar(Avaliacao avaliacao, String evento, Usuario autor, String detalhe) {
        HistoricoAvaliacao h = new HistoricoAvaliacao();
        h.setAvaliacao(avaliacao);
        h.setEvento(evento);
        h.setAutor(autor);
        h.setDetalhe(detalhe);
        h.setCriadoEm(Instant.now(relogio));
        repositorio.save(h);
    }
}
