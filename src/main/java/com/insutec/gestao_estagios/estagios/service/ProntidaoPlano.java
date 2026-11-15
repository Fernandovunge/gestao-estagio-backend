package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * O plano de atividades está pronto quando há atividades não canceladas e todas têm prazo dentro
 * das datas atuais do estágio (spec 2026-11-15). Sem ele, o estágio não começa.
 */
@Component
public class ProntidaoPlano {

    private final AtividadeRepository atividades;

    public ProntidaoPlano(AtividadeRepository atividades) {
        this.atividades = atividades;
    }

    public boolean pronto(Estagio e) {
        return pronto(e, atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId()));
    }

    /** Os estágios com plano pronto, numa só consulta. */
    public Set<Long> prontos(Collection<Estagio> estagios) {
        if (estagios.isEmpty()) {
            return Set.of();
        }
        Map<Long, List<Atividade>> porEstagio = atividades.findByEstagio_IdIn(
                        estagios.stream().map(Estagio::getId).toList()).stream()
                .collect(Collectors.groupingBy(a -> a.getEstagio().getId()));
        return estagios.stream()
                .filter(e -> pronto(e, porEstagio.getOrDefault(e.getId(), List.of())))
                .map(Estagio::getId)
                .collect(Collectors.toSet());
    }

    public static boolean pronto(Estagio e, List<Atividade> doEstagio) {
        if (e.getDataInicio() == null || e.getDataFim() == null) {
            return false;
        }
        List<Atividade> validas = doEstagio.stream().filter(a -> a.getEstado() != EstadoAtividade.CANCELADA).toList();
        return !validas.isEmpty() && validas.stream().allMatch(a ->
                !a.getPrazo().isBefore(e.getDataInicio()) && !a.getPrazo().isAfter(e.getDataFim()));
    }
}
