package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.eventos.EstagioRegistado;
import com.insutec.gestao_estagios.estagios.repository.HistoricoEstagioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class HistoricoEstagiosTest {

    private final ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
    private final HistoricoEstagios historico = new HistoricoEstagios(mock(HistoricoEstagioRepository.class),
            relogio("2026-11-04T10:00:00Z"), eventos);

    @Test
    void registarPublicaEvento() {
        var e = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));

        historico.registar(e, EventoEstagio.HORARIO_ALTERADO, OrigemEstagio.EMPRESA, usuario(20, "s@x.ao"), "08:00");

        verify(eventos).publishEvent(new EstagioRegistado(1L, EventoEstagio.HORARIO_ALTERADO, 20L, "08:00"));
    }

    @Test
    void sistemaPublicaSemAutor() {
        var e = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));

        historico.registar(e, EventoEstagio.INICIADO, OrigemEstagio.SISTEMA, null, null);

        verify(eventos).publishEvent(new EstagioRegistado(1L, EventoEstagio.INICIADO, null, null));
    }
}
