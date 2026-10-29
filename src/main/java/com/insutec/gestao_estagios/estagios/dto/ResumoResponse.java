package com.insutec.gestao_estagios.estagios.dto;

import java.math.BigDecimal;

/** Indicadores do estágio para a nota base da Fase 5 (spec §7). Percentagens com 1 casa decimal. */
public record ResumoResponse(
        int diasPrevistos,
        int diasComRegisto,
        int faltasJustificadas,
        int diasEmFalta,
        Double assiduidade,
        Double pontualidade,
        BigDecimal horasValidadas,
        BigDecimal horasSubmetidas,
        BigDecimal horasPrevistas,
        BigDecimal horasExtra,
        Registos registos,
        Tarefas tarefas,
        long observacoes) {

    public record Registos(int submetidos, int validados, int devolvidos, int devolvidosNaoCorrigidos) {
    }

    public record Tarefas(int atribuidas, int concluidas, int concluidasNoPrazo, int canceladas,
                          int abertasAtrasadas, int reaberturas) {
    }
}
