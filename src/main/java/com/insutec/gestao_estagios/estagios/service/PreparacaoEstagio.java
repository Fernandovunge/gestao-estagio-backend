package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.HorarioEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.LocalEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/**
 * Regras do horário de um estágio (datas, 4–60 h semanais, dias presenciais, local, mínimo de 80 h),
 * usadas na preparação pela empresa e no pedido de estágio externo.
 */
@Component
public class PreparacaoEstagio {

    public static final int PAUSA_POR_OMISSAO = 60;
    public static final int RAIO_POR_OMISSAO = 300;

    /** Horário já validado e normalizado. */
    public record Horario(LocalDate inicio, LocalDate fim, EnumSet<DayOfWeek> dias, LocalTime entrada, LocalTime saida,
                          int pausa, BigDecimal horasSemanais, Modalidade modalidade,
                          EnumSet<DayOfWeek> presenciais, LocalEstagio local) {
    }

    private final EstagiosProperties propriedades;
    private final AvaliacaoProperties avaliacao;

    public PreparacaoEstagio(EstagiosProperties propriedades, AvaliacaoProperties avaliacao) {
        this.propriedades = propriedades;
        this.avaliacao = avaliacao;
    }

    public Horario validar(HorarioEstagio h) {
        validarDatas(h.dataInicio(), h.dataFim());
        if (new HashSet<>(h.diasTrabalho()).size() != h.diasTrabalho().size()) {
            throw new RegraNegocioException("Os dias de trabalho não podem repetir-se.");
        }
        EnumSet<DayOfWeek> dias = EnumSet.copyOf(h.diasTrabalho());
        int pausa = h.pausaMinutos() == null ? PAUSA_POR_OMISSAO : h.pausaMinutos();
        BigDecimal semanais = horasSemanais(h.horaEntrada(), h.horaSaida(), pausa, dias);
        EnumSet<DayOfWeek> presenciais = diasPresenciais(h, dias);
        LocalEstagio local = local(h);
        exigirHorasMinimas(h, pausa, dias);
        return new Horario(h.dataInicio(), h.dataFim(), dias, h.horaEntrada(), h.horaSaida(), pausa, semanais,
                h.modalidade(), presenciais, local);
    }

    public void aplicar(Estagio e, Horario h) {
        e.setDataInicio(h.inicio());
        e.setDataFim(h.fim());
        e.setDiasTrabalho(h.dias());
        e.setHoraEntrada(h.entrada());
        e.setHoraSaida(h.saida());
        e.setPausaMinutos(h.pausa());
        e.setHorasSemanais(h.horasSemanais());
        e.setModalidade(h.modalidade());
        e.setDiasPresenciais(h.presenciais());
        e.setLocal(h.local());
    }

    public void validarDatas(LocalDate inicio, LocalDate fim) {
        if (!fim.isAfter(inicio)) {
            throw new RegraNegocioException("A data de fim tem de ser depois da data de início.");
        }
        if (fim.isAfter(inicio.plusMonths(propriedades.getDuracaoMaximaMeses()))) {
            throw new RegraNegocioException("O estágio não pode durar mais de "
                    + propriedades.getDuracaoMaximaMeses() + " meses.");
        }
    }

    /** (saída − entrada − pausa) × dias; tem de dar entre 4 e 60 horas semanais. */
    public static BigDecimal horasSemanais(LocalTime entrada, LocalTime saida, int pausa, Set<DayOfWeek> dias) {
        if (!saida.isAfter(entrada)) {
            throw new RegraNegocioException("A hora de saída tem de ser depois da hora de entrada.");
        }
        BigDecimal semanais = CalculoHoras.horasDiarias(entrada, saida, pausa)
                .multiply(BigDecimal.valueOf(dias.size()));
        if (semanais.compareTo(BigDecimal.valueOf(4)) < 0 || semanais.compareTo(BigDecimal.valueOf(60)) > 0) {
            throw new RegraNegocioException("O horário dá " + semanais.setScale(1).toPlainString().replace('.', ',')
                    + " horas semanais; deve estar entre 4 e 60.");
        }
        return semanais;
    }

    private static EnumSet<DayOfWeek> diasPresenciais(HorarioEstagio h, Set<DayOfWeek> dias) {
        if (h.modalidade() != Modalidade.HIBRIDO) {
            return EnumSet.noneOf(DayOfWeek.class);
        }
        if (h.diasPresenciais() == null || h.diasPresenciais().isEmpty()) {
            throw new RegraNegocioException("Indique os dias presenciais do estágio híbrido.");
        }
        if (!dias.containsAll(h.diasPresenciais())) {
            throw new RegraNegocioException("Os dias presenciais têm de ser dias de trabalho.");
        }
        return EnumSet.copyOf(h.diasPresenciais());
    }

    private static LocalEstagio local(HorarioEstagio h) {
        if (h.modalidade() == Modalidade.REMOTO) {
            return null;
        }
        if (h.local() == null) {
            throw new RegraNegocioException("O local do estágio é obrigatório para estágios presenciais ou híbridos.");
        }
        return new LocalEstagio(h.local().latitude(), h.local().longitude(),
                h.local().raioMetros() == null ? RAIO_POR_OMISSAO : h.local().raioMetros());
    }

    /** Regulamento do INSUTEC: pelo menos 80 h de estágio (verificado já na preparação). */
    private void exigirHorasMinimas(HorarioEstagio h, int pausa, Set<DayOfWeek> dias) {
        long diasNoPeriodo = h.dataInicio().datesUntil(h.dataFim().plusDays(1))
                .filter(d -> dias.contains(d.getDayOfWeek()))
                .count();
        BigDecimal previstas = CalculoHoras.horasDiarias(h.horaEntrada(), h.horaSaida(), pausa)
                .multiply(BigDecimal.valueOf(diasNoPeriodo));
        if (previstas.compareTo(BigDecimal.valueOf(avaliacao.getHorasMinimas())) < 0) {
            throw new RegraNegocioException("O estágio prevê " + previstas.intValue() + " horas; o mínimo é "
                    + avaliacao.getHorasMinimas() + ".");
        }
    }
}
