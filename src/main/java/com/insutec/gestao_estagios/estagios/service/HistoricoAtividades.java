package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.HistoricoAtividade;
import com.insutec.gestao_estagios.estagios.repository.HistoricoAtividadeRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/** Uma linha no histórico de uma atividade. autor null = sistema. */
@Component
public class HistoricoAtividades {

    private final HistoricoAtividadeRepository repositorio;
    private final Clock relogio;

    public HistoricoAtividades(HistoricoAtividadeRepository repositorio, Clock relogio) {
        this.repositorio = repositorio;
        this.relogio = relogio;
    }

    public void registar(Atividade a, String evento, Usuario autor, String detalhe) {
        HistoricoAtividade h = new HistoricoAtividade();
        h.setAtividade(a);
        h.setEvento(evento);
        h.setAutor(autor);
        h.setDetalhe(detalhe == null ? null : detalhe.length() > 1000 ? detalhe.substring(0, 1000) : detalhe);
        h.setCriadoEm(Instant.now(relogio));
        repositorio.save(h);
    }
}
