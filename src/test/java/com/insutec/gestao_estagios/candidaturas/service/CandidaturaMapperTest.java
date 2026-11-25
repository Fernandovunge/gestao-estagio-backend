package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static com.insutec.gestao_estagios.candidaturas.service.Cenario.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** O estudante vê na candidatura confirmada se o estágio foi interrompido (2026-11-25). */
class CandidaturaMapperTest {

    private final EstagioRepository estagios = mock(EstagioRepository.class);
    private final CandidaturaMapper mapper = new CandidaturaMapper(estagios);

    private Candidatura confirmada() {
        return candidatura(61, vaga(20, empresa(3), 1), estudante(10), EstadoCandidatura.CONFIRMADA);
    }

    private Estagio estagio(EstadoEstagio estado) {
        Estagio e = new Estagio();
        e.setEstado(estado);
        if (estado == EstadoEstagio.INTERROMPIDO) {
            e.setMotivoInterrupcao("Desistência");
            e.setInterrompidoEm(LocalDate.of(2026, 11, 16));
        }
        return e;
    }

    @Test
    void confirmadaComEstagioInterrompidoTrazOMotivoEADia() {
        when(estagios.findByCandidatura_Id(61L)).thenReturn(Optional.of(estagio(EstadoEstagio.INTERROMPIDO)));

        CandidaturaResponse r = mapper.paraEstudante(confirmada());

        assertThat(r.estado()).isEqualTo(EstadoCandidatura.CONFIRMADA);
        assertThat(r.estagioInterrompido()).isTrue();
        assertThat(r.motivoInterrupcao()).isEqualTo("Desistência");
        assertThat(r.interrompidoEm()).isEqualTo(LocalDate.of(2026, 11, 16));
    }

    @Test
    void confirmadaComEstagioEmCursoNaoEstaInterrompida() {
        when(estagios.findByCandidatura_Id(61L)).thenReturn(Optional.of(estagio(EstadoEstagio.EM_CURSO)));

        CandidaturaResponse r = mapper.paraEstudante(confirmada());

        assertThat(r.estagioInterrompido()).isFalse();
        assertThat(r.motivoInterrupcao()).isNull();
        assertThat(r.interrompidoEm()).isNull();
    }

    @Test
    void candidaturaNaoConfirmadaNaoProcuraOEstagio() {
        CandidaturaResponse r = mapper.paraEstudante(
                candidatura(62, vaga(21, empresa(3), 1), estudante(10), EstadoCandidatura.SUBMETIDA));

        assertThat(r.estagioInterrompido()).isFalse();
        verifyNoInteractions(estagios);
    }
}
