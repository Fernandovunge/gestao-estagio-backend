package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.ResumoResponse;
import com.insutec.gestao_estagios.estagios.entity.Aviso;
import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Calcula os indicadores do estágio (spec da Fase 4, §7). Classe pura: recebe
 * os dados e o "hoje" e não acede à base.
 */
public final class ResumoEstagio {

    /** interrompidoEm: null se não foi interrompido; os dias contam só até à véspera. */
    public record Dados(LocalDate inicioEfetivo, LocalDate dataFim, LocalDate interrompidoEm,
                        Set<DayOfWeek> diasTrabalho, BigDecimal horasSemanais,
                        List<RegistoDiario> registos, List<DiaEspecial> especiais, List<Atividade> atividades,
                        long observacoes) {
    }

    private ResumoEstagio() {
    }

    public static ResumoResponse calcular(Dados d, LocalDate hoje, Instant agora, EstagiosProperties p) {
        Duration correcao = Duration.ofDays(p.getPrazoCorrecaoDias());
        // Presença: submetido, validado, ou devolvido ainda no prazo de correção.
        // ABERTO (dia não fechado) e FALTA nunca contam.
        Predicate<RegistoDiario> valido = r -> switch (r.getEstado()) {
            case SUBMETIDO, VALIDADO -> true;
            case DEVOLVIDO -> agora.isBefore(r.getDevolvidoEm().plus(correcao));
            case ABERTO, FALTA -> false;
        };
        Map<LocalDate, RegistoDiario> porData = d.registos().stream()
                .collect(Collectors.toMap(RegistoDiario::getData, r -> r, (a, b) -> a));
        Map<LocalDate, TipoDiaEspecial> especiais = d.especiais().stream()
                .collect(Collectors.toMap(DiaEspecial::getData, DiaEspecial::getTipo, (a, b) -> a));

        int previstos = 0, comRegisto = 0, emFalta = 0, justificadas = 0;
        long diasPeriodo = 0;
        if (d.inicioEfetivo() != null) {
            LocalDate fim = d.dataFim().isBefore(hoje) ? d.dataFim() : hoje;
            if (d.interrompidoEm() != null && d.interrompidoEm().minusDays(1).isBefore(fim)) {
                fim = d.interrompidoEm().minusDays(1);
            }
            for (LocalDate dia = d.inicioEfetivo(); !dia.isAfter(fim); dia = dia.plusDays(1)) {
                diasPeriodo++;
                TipoDiaEspecial especial = especiais.get(dia);
                if (especial == TipoDiaEspecial.FALTA_JUSTIFICADA) {
                    justificadas++;
                }
                if (especial != null || !d.diasTrabalho().contains(dia.getDayOfWeek())) {
                    continue;
                }
                previstos++;
                RegistoDiario r = porData.get(dia);
                if (r != null && valido.test(r)) {
                    comRegisto++;
                } else if ((r != null && r.getEstado() == EstadoRegisto.FALTA)
                        || hoje.isAfter(dia.plusDays(p.getPrazoRegistoDias()))) {
                    // Uma FALTA marcada pelo supervisor conta logo, sem esperar pelo prazo.
                    emFalta++;
                }
            }
        }

        List<RegistoDiario> registos = d.registos();
        long noPrazo = registos.stream().filter(RegistoDiario::isNoPrazo).count();
        BigDecimal horasPrevistas = d.horasSemanais()
                .multiply(BigDecimal.valueOf(diasPeriodo))
                .divide(BigDecimal.valueOf(7), 1, RoundingMode.HALF_UP);

        return new ResumoResponse(
                previstos,
                comRegisto,
                justificadas,
                emFalta,
                percentagem(comRegisto, comRegisto + emFalta),
                percentagem(noPrazo, registos.size()),
                percentagem(contar(registos, r -> r.getEntradaEm() != null && !temAviso(r, Aviso.ATRASO)),
                        contar(registos, r -> r.getEntradaEm() != null)),
                soma(registos, r -> r.getEstado() == EstadoRegisto.VALIDADO),
                soma(registos, r -> r.getEstado() != EstadoRegisto.FALTA),
                horasPrevistas,
                soma(registos, r -> r.getEstado() == EstadoRegisto.VALIDADO
                        && !d.diasTrabalho().contains(r.getData().getDayOfWeek())),
                new ResumoResponse.Registos(
                        contar(registos, r -> r.getEstado() == EstadoRegisto.SUBMETIDO),
                        contar(registos, r -> r.getEstado() == EstadoRegisto.VALIDADO),
                        contar(registos, r -> r.getEstado() == EstadoRegisto.DEVOLVIDO),
                        contar(registos, r -> r.getEstado() == EstadoRegisto.DEVOLVIDO && !valido.test(r)),
                        contar(registos, r -> r.getEstado() == EstadoRegisto.FALTA),
                        contar(registos, r -> r.getEstado() == EstadoRegisto.ABERTO)),
                atividades(d.atividades(), hoje),
                d.observacoes(),
                avisos(registos));
    }

    private static boolean temAviso(RegistoDiario r, Aviso aviso) {
        return r.getAvisos() != null && r.getAvisos().contains(aviso);
    }

    private static Map<Aviso, Integer> avisos(List<RegistoDiario> registos) {
        Map<Aviso, Integer> contagem = new EnumMap<>(Aviso.class);
        for (Aviso a : Aviso.values()) {
            contagem.put(a, contar(registos, r -> temAviso(r, a)));
        }
        return contagem;
    }

    private static ResumoResponse.Atividades atividades(List<Atividade> todas, LocalDate hoje) {
        List<Atividade> ativas = todas.stream().filter(a -> a.getEstado() != EstadoAtividade.CANCELADA).toList();
        int validadas = contar(ativas, a -> a.getEstado() == EstadoAtividade.VALIDADA);
        int base = contar(ativas, a -> a.getPrazo().isBefore(hoje)
                || a.getEstado() == EstadoAtividade.VALIDADA || a.getEstado() == EstadoAtividade.REJEITADA);
        return new ResumoResponse.Atividades(
                ativas.size(),
                validadas,
                contar(ativas, a -> a.getEstado() == EstadoAtividade.REJEITADA),
                contar(ativas, a -> a.getEstado() == EstadoAtividade.NAO_ENTREGUE),
                contar(ativas, a -> a.getEstado() == EstadoAtividade.POR_SUBMETER),
                contar(ativas, a -> a.getEstado() == EstadoAtividade.SUBMETIDA),
                percentagem(validadas, base),
                contar(ativas, a -> a.getEstado() == EstadoAtividade.EM_EXECUCAO),
                contar(ativas, a -> a.getEstado() == EstadoAtividade.EM_CORRECAO),
                new ResumoResponse.Progresso(
                        (int) ativas.stream().flatMap(a -> a.getTarefas().stream())
                                .filter(com.insutec.gestao_estagios.estagios.entity.AtividadeTarefa::isFeita).count(),
                        (int) ativas.stream().mapToLong(a -> a.getTarefas().size()).sum()));
    }

    private static <T> int contar(List<T> lista, Predicate<T> filtro) {
        return (int) lista.stream().filter(filtro).count();
    }

    private static BigDecimal soma(List<RegistoDiario> registos, Predicate<RegistoDiario> filtro) {
        return registos.stream().filter(filtro).map(RegistoDiario::getHoras)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** null quando não há base (evita divisão por zero). */
    private static Double percentagem(long parte, long total) {
        if (total == 0) {
            return null;
        }
        return BigDecimal.valueOf(parte * 100L)
                .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
