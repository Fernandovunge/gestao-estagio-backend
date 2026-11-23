package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * O plano de atividades está pronto quando há atividades não canceladas e todas têm prazo dentro
 * das datas atuais do estágio (spec 2026-11-15) e nenhuma por submeter tem o prazo já passado (um estágio que
 * arranca atrasado não começa com atividades logo "não entregues"). Sem ele, o estágio não começa.
 */
@Component
public class ProntidaoPlano {

    private final AtividadeRepository atividades;
    private final Clock relogio;

    public ProntidaoPlano(AtividadeRepository atividades, Clock relogio) {
        this.atividades = atividades;
        this.relogio = relogio;
    }

    public boolean pronto(Estagio e) {
        return pronto(e, hoje(), atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId()));
    }

    private LocalDate hoje() {
        return LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
    }


    public static boolean pronto(Estagio e, LocalDate hoje, List<Atividade> doEstagio) {
        if (e.getDataInicio() == null || e.getDataFim() == null) {
            return false;
        }
        List<Atividade> validas = doEstagio.stream().filter(a -> a.getEstado() != EstadoAtividade.CANCELADA).toList();
        // Interno: os prazos calculados pelas horas são recalculados no arranque; não bloqueiam (spec 2026-11-23).
        return !validas.isEmpty() && validas.stream().allMatch(a -> (e.isInterno() && a.isPrazoCalculado())
                || (!a.getPrazo().isBefore(e.getDataInicio()) && !a.getPrazo().isAfter(e.getDataFim())
                        && !(a.getEstado() == EstadoAtividade.POR_SUBMETER && a.getPrazo().isBefore(hoje))));
    }
}
