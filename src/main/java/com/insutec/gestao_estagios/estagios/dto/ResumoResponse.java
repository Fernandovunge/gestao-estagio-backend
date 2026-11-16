package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.Aviso;

import java.math.BigDecimal;
import java.util.Map;

/** Indicadores do estágio para a nota base da Fase 5 (spec §7). Percentagens com 1 casa decimal. */
public record ResumoResponse(
        int diasPrevistos,
        int diasComRegisto,
        int faltasJustificadas,
        int diasEmFalta,
        Double assiduidade,
        Double pontualidade,
        /** Fase 5: dias sem ATRASO ÷ dias com entrada marcada, em %. */
        Double pontualidadeChegada,
        BigDecimal horasValidadas,
        BigDecimal horasSubmetidas,
        BigDecimal horasPrevistas,
        BigDecimal horasExtra,
        Registos registos,
        Atividades atividades,
        long observacoes,
        /** Fase 5: número de registos com cada aviso (todos os tipos, 0 quando não há). */
        Map<Aviso, Integer> avisos) {

    public record Registos(int submetidos, int validados, int devolvidos, int devolvidosNaoCorrigidos,
                           int faltas, int abertos) {
    }

    /**
     * Plano de atividades. total = não canceladas; percentagemCumprida = validadas ÷ (não canceladas com
     * prazo já passado ou já decididas), null sem base.
     */
    /** emExecucao, emCorrecao e progressoTarefas: spec 2026-11-16 (os outros como na V19). */
    public record Atividades(int total, int validadas, int rejeitadas, int naoEntregues, int porSubmeter,
                             int submetidas, Double percentagemCumprida, int emExecucao, int emCorrecao,
                             Progresso progressoTarefas) {
    }

    /** Tarefas feitas / total, somadas em todas as atividades não canceladas. */
    public record Progresso(int feitas, int total) {
    }
}
