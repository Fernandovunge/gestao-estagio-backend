package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNaoEntregue;
import com.insutec.gestao_estagios.estagios.eventos.AtividadePrazoProximo;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Corre com as transições de hora a hora (spec 2026-11-15): fecha como não entregues as atividades
 * com o prazo passado e lembra, uma só vez, as que terminam nos próximos 2 dias. Idempotente.
 */
@Component
public class PrazosAtividades {

    static final int DIAS_LEMBRETE = 2;

    private final AtividadeRepository atividades;
    private final HistoricoAtividades historico;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    public PrazosAtividades(AtividadeRepository atividades, HistoricoAtividades historico,
                            ApplicationEventPublisher eventos, Clock relogio) {
        this.atividades = atividades;
        this.historico = historico;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    public record Resultado(int naoEntregues, int lembretes) {
    }

    @Transactional
    public Resultado processar() {
        LocalDate hoje = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
        int naoEntregues = 0;
        for (Atividade a : atividades.porSubmeterAtrasadas(hoje)) {
            a.setEstado(EstadoAtividade.NAO_ENTREGUE);
            historico.registar(a, "NAO_ENTREGUE", null, null);
            eventos.publishEvent(new AtividadeNaoEntregue(a.getId()));
            naoEntregues++;
        }
        int lembretes = 0;
        for (Atividade a : atividades.paraLembrar(hoje, hoje.plusDays(DIAS_LEMBRETE))) {
            a.setLembreteEnviado(true);
            eventos.publishEvent(new AtividadePrazoProximo(a.getId()));
            lembretes++;
        }
        atividades.flush();
        return new Resultado(naoEntregues, lembretes);
    }
}
