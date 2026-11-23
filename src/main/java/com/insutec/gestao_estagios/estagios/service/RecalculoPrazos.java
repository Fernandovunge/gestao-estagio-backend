package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.AtividadeFase;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;
import com.insutec.gestao_estagios.estagios.eventos.PlanoAlterado;
import com.insutec.gestao_estagios.estagios.repository.AtividadeFaseRepository;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Recalcula os prazos calculados das atividades de um estágio interno (spec 2026-11-23, secção 3): quando o horário
 * muda, quando se marca ou tira um feriado e no arranque. Nunca mexe em prazos mudados à mão, em atividades entregues,
 * validadas ou canceladas, nem (em curso) em prazos que já passaram.
 */
@Service
public class RecalculoPrazos {

    private static final Set<EstadoAtividade> FORA = EnumSet.of(EstadoAtividade.SUBMETIDA, EstadoAtividade.VALIDADA,
            EstadoAtividade.CANCELADA);

    private final AtividadeRepository atividades;
    private final AtividadeFaseRepository fases;
    private final DiaEspecialRepository diasEspeciais;
    private final HistoricoPlano historicoPlano;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    public RecalculoPrazos(AtividadeRepository atividades, AtividadeFaseRepository fases, DiaEspecialRepository diasEspeciais,
                           HistoricoPlano historicoPlano, ApplicationEventPublisher eventos, Clock relogio) {
        this.atividades = atividades;
        this.fases = fases;
        this.diasEspeciais = diasEspeciais;
        this.historicoPlano = historicoPlano;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    /** Com o horário atual: em preparação desde o início (todos), em curso desde o início efetivo (só os de hoje em diante). */
    @Transactional
    public int recalcular(Estagio e, Usuario quem) {
        boolean preparacao = e.getEstado() == EstadoEstagio.EM_PREPARACAO;
        if (preparacao) {
            return aplicar(e, quem, e.getDataInicio(), BigDecimal.ZERO, false);
        }
        // Em curso: a partir da âncora (última mudança de horário), se houver; senão desde o início efetivo.
        if (e.getPrazosAncora() != null && e.getPrazosHorasAncora() != null) {
            return aplicar(e, quem, e.getPrazosAncora().plusDays(1), e.getPrazosHorasAncora(), true);
        }
        return aplicar(e, quem, e.getInicioEfetivo(), BigDecimal.ZERO, true);
    }

    /**
     * Em curso, depois de mudar o horário: as horas previstas até {@code ate} (inclusive) contam com o horário antigo
     * ({@code horasPorDiaAte}); daí em diante, com o novo. O passado não se reescreve.
     */
    @Transactional
    public int recalcular(Estagio e, Usuario quem, BigDecimal horasPorDiaAte, LocalDate ate) {
        if (e.getInicioEfetivo() == null || ate.isBefore(e.getInicioEfetivo())) {
            return recalcular(e, quem);
        }
        Set<LocalDate> feriados = feriados(e);
        // As horas até à âncora anterior ficam como estão; só os dias depois dela contam com o horário que acabou.
        boolean comAncora = e.getPrazosAncora() != null && e.getPrazosHorasAncora() != null && !ate.isBefore(e.getPrazosAncora());
        LocalDate desde = comAncora ? e.getPrazosAncora().plusDays(1) : e.getInicioEfetivo();
        BigDecimal antes = comAncora ? e.getPrazosHorasAncora() : BigDecimal.ZERO;
        long diasPrevistos = desde.isAfter(ate) ? 0 : desde.datesUntil(ate.plusDays(1))
                .filter(d -> e.getDiasTrabalho().contains(d.getDayOfWeek()) && !feriados.contains(d))
                .count();
        BigDecimal previstas = antes.add(horasPorDiaAte.multiply(BigDecimal.valueOf(diasPrevistos)));
        e.setPrazosAncora(ate);
        e.setPrazosHorasAncora(previstas);
        return aplicar(e, quem, ate.plusDays(1), previstas, true);
    }

    /** No arranque (já com o início efetivo): todos os prazos calculados por entregar contam a partir desse dia. */
    @Transactional
    public int recalcularNoArranque(Estagio e) {
        e.setPrazosAncora(null);
        e.setPrazosHorasAncora(null);
        return aplicar(e, null, e.getInicioEfetivo(), BigDecimal.ZERO, false);
    }

    /** O maior prazo calculado das atividades não canceladas (null se não houver): o fim do plano com o horário atual. */
    @Transactional(readOnly = true)
    public LocalDate fimDoPlano(Estagio e) {
        if (!e.isInterno() || e.getId() == null) {
            return null;
        }
        return atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId()).stream()
                .filter(a -> a.isPrazoCalculado() && a.getEstado() != EstadoAtividade.CANCELADA)
                .map(Atividade::getPrazo)
                .max(LocalDate::compareTo)
                .orElse(null);
    }

    private int aplicar(Estagio e, Usuario quem, LocalDate base, BigDecimal jaPrevistas, boolean soDeHojeEmDiante) {
        if (!e.isInterno() || base == null || e.getHoraEntrada() == null || e.getDiasTrabalho() == null || e.getDiasTrabalho().isEmpty()) {
            return 0;
        }
        BigDecimal porDia = PrazosPorHoras.horasPorDia(e.getHoraEntrada(), e.getHoraSaida(),
                e.getPausaMinutos() == null ? PreparacaoEstagio.PAUSA_POR_OMISSAO : e.getPausaMinutos());
        if (porDia.signum() <= 0) {
            return 0;
        }
        Map<Long, PrazosPorHoras.Janela> janelas = janelas(e, base, porDia, jaPrevistas);
        LocalDate hoje = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
        int mudaram = 0;
        for (Atividade a : atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId())) {
            PrazosPorHoras.Janela j = a.getFase() == null ? null : janelas.get(a.getFase().getId());
            if (j == null || !a.isPrazoCalculado() || FORA.contains(a.getEstado()) || (soDeHojeEmDiante && a.getPrazo().isBefore(hoje))) {
                continue;
            }
            LocalDate prazo = soDeHojeEmDiante && j.prazo().isBefore(hoje) ? hoje : j.prazo();
            if (!prazo.equals(a.getPrazo()) || !Objects.equals(j.inicio(), a.getDataInicioPrevista())) {
                if (!prazo.equals(a.getPrazo())) {
                    a.setLembreteEnviado(false);
                    mudaram++;
                }
                a.setPrazo(prazo);
                a.setDataInicioPrevista(j.inicio());
            }
        }
        if (mudaram > 0) {
            historicoPlano.registar(e.getId(), "PRAZOS_RECALCULADOS", quem,
                    mudaram + (mudaram == 1 ? " atividade" : " atividades") + " com novo prazo.");
            eventos.publishEvent(new PlanoAlterado(e.getId(), quem == null ? null : quem.getId()));
        }
        return mudaram;
    }

    /**
     * A janela de cada módulo (fase com horas), contando a partir de {@code base}. Os módulos cujas horas já cabem nas
     * {@code jaPrevistas} ficam de fora (não se mexe neles); o primeiro que falta conta só o que lhe resta.
     */
    private Map<Long, PrazosPorHoras.Janela> janelas(Estagio e, LocalDate base, BigDecimal porDia, BigDecimal jaPrevistas) {
        List<AtividadeFase> modulos = fases.findByEstagio_IdOrderByOrdemAsc(e.getId()).stream()
                .filter(f -> f.getHoras() != null && f.getHoras().signum() > 0)
                .toList();
        List<AtividadeFase> porFazer = new ArrayList<>();
        List<BigDecimal> horas = new ArrayList<>();
        BigDecimal acumulado = BigDecimal.ZERO;
        for (AtividadeFase f : modulos) {
            acumulado = acumulado.add(f.getHoras());
            BigDecimal falta = acumulado.subtract(jaPrevistas);
            if (falta.signum() > 0) {
                porFazer.add(f);
                horas.add(falta.min(f.getHoras()));
            }
        }
        List<PrazosPorHoras.Janela> calculadas = PrazosPorHoras.modulos(base, e.getDiasTrabalho(), porDia, feriados(e), horas);
        Map<Long, PrazosPorHoras.Janela> porFase = new HashMap<>();
        for (int i = 0; i < porFazer.size(); i++) {
            porFase.put(porFazer.get(i).getId(), calculadas.get(i));
        }
        return porFase;
    }

    private Set<LocalDate> feriados(Estagio e) {
        return diasEspeciais.findByEstagio_IdOrderByData(e.getId()).stream()
                .filter(d -> d.getTipo() == TipoDiaEspecial.FERIADO_DISPENSA)
                .map(d -> d.getData())
                .collect(Collectors.toSet());
    }
}
