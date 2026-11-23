package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** O que falta para o estágio começar (spec da Fase 4, §1). Sem acesso à base. */
public final class Pendencias {

    private Pendencias() {
    }

    public static List<String> de(Estagio e, SituacaoDocumental docs, boolean planoPronto) {
        List<String> falta = new ArrayList<>();
        if (e.isExterno()) {
            // Sem supervisor: o orientador confirma o horário que a empresa definiu.
            if (e.getHorarioConfirmadoEm() == null) {
                falta.add("Falta o orientador confirmar o horário.");
            }
        } else if (e.isInterno()) {
            // Interno: o professor-orientador acompanha e o horário já vem da coordenação (spec 2026-11-23).
        } else if (e.getSupervisor() == null) {
            falta.add(FALTA_SUPERVISOR);
        }
        if (e.getOrientador() == null) {
            falta.add("Falta o orientador.");
        }
        falta.addAll(preparacaoSemSupervisor(e, planoPronto));
        if (!docs.documentosValidados()) {
            List<String> nomes = Stream.of(docs.obrigatoriosEmFalta(), docs.pendentes(), docs.rejeitados())
                    .flatMap(List::stream)
                    .toList();
            falta.add("Documentos por validar: " + String.join(", ", nomes));
        }
        return falta;
    }

    private static final String FALTA_SUPERVISOR = "Falta o supervisor.";
    static final String FALTA_PLANO = "Falta o plano de atividades.";

    /** Só o que cabe à empresa preparar: supervisor, datas, horário, local e plano (sem orientador nem documentos). */
    public static List<String> daPreparacao(Estagio e, boolean planoPronto) {
        List<String> falta = new ArrayList<>();
        if (e.getSupervisor() == null) {
            falta.add(FALTA_SUPERVISOR);
        }
        falta.addAll(preparacaoSemSupervisor(e, planoPronto));
        return falta;
    }

    private static List<String> preparacaoSemSupervisor(Estagio e, boolean planoPronto) {
        List<String> falta = new ArrayList<>();
        if (e.getDataInicio() == null || e.getDataFim() == null) {
            falta.add("Faltam as datas de início e fim.");
        }
        if (e.getHoraEntrada() == null || e.getDiasTrabalho() == null || e.getDiasTrabalho().isEmpty()) {
            falta.add("Falta o horário e os dias de trabalho.");
        }
        if (e.getModalidade() == null || (e.getModalidade() != Modalidade.REMOTO && e.getLocal() == null)) {
            falta.add("Falta o local do estágio.");
        }
        if (!planoPronto) {
            falta.add(FALTA_PLANO);
        }
        return falta;
    }

    /** Em preparação, com a data de início já passada e ainda com pendências. */
    public static boolean atrasado(Estagio e, List<String> pendencias, LocalDate hoje) {
        return e.getEstado() == EstadoEstagio.EM_PREPARACAO
                && e.getDataInicio() != null
                && hoje.isAfter(e.getDataInicio())
                && !pendencias.isEmpty();
    }
}
