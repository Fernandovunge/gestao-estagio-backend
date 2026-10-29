package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/** Cria o estágio quando o estudante confirma a oferta (na mesma transação). */
@Component
public class CriacaoEstagio {

    private final EstagioRepository estagioRepository;
    private final HistoricoEstagios historico;
    private final Clock relogio;

    public CriacaoEstagio(EstagioRepository estagioRepository, HistoricoEstagios historico, Clock relogio) {
        this.estagioRepository = estagioRepository;
        this.historico = historico;
        this.relogio = relogio;
    }

    @Transactional
    public Estagio criar(Candidatura c) {
        Estagio e = new Estagio();
        e.setCandidatura(c);
        e.setEstudante(c.getEstudante());
        e.setVaga(c.getVaga());
        e.setEmpresa(c.getVaga().getEmpresa());
        e.setEstado(EstadoEstagio.EM_PREPARACAO);
        e.setConfirmadoEm(Instant.now(relogio));
        Estagio guardado = estagioRepository.save(e);
        historico.registar(guardado, EventoEstagio.CRIADO, OrigemEstagio.ESTUDANTE,
                c.getEstudante().getUsuario(), null);
        return guardado;
    }
}
