package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static com.insutec.gestao_estagios.estagios.CenarioEstagio.candidaturaConfirmada;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CriacaoEstagioTest {

    @Mock private EstagioRepository estagioRepository;
    @Mock private HistoricoEstagios historico;

    @Test
    void criaEmPreparacaoComOsDadosDaCandidatura() {
        when(estagioRepository.save(any(Estagio.class))).thenAnswer(inv -> inv.getArgument(0));
        CriacaoEstagio criacao = new CriacaoEstagio(estagioRepository, historico, relogio("2026-10-29T10:00:00Z"));
        Candidatura c = candidaturaConfirmada(7);

        Estagio e = criacao.criar(c);

        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
        assertThat(e.getCandidatura()).isSameAs(c);
        assertThat(e.getEstudante()).isSameAs(c.getEstudante());
        assertThat(e.getVaga()).isSameAs(c.getVaga());
        assertThat(e.getEmpresa()).isSameAs(c.getVaga().getEmpresa());
        assertThat(e.getConfirmadoEm()).isEqualTo(Instant.parse("2026-10-29T10:00:00Z"));
        verify(historico).registar(e, EventoEstagio.CRIADO, OrigemEstagio.ESTUDANTE,
                c.getEstudante().getUsuario(), null);
    }
}
