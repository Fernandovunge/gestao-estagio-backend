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
        Tarefas tarefas,
        long observacoes,
        /** Fase 5: número de registos com cada aviso (todos os tipos, 0 quando não há). */
        Map<Aviso, Integer> avisos) {

    public record Registos(int submetidos, int validados, int devolvidos, int devolvidosNaoCorrigidos,
                           int faltas, int abertos) {
    }

    public record Tarefas(int atribuidas, int concluidas, int concluidasNoPrazo, int canceladas,
                          int abertasAtrasadas, int reaberturas) {
    }
}
