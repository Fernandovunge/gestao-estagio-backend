package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.ResultadoAvaliacao;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Avaliação, filtrada por quem pede (spec Fase 5, §8): critérios, h, nota,
 * resultado, parecer e histórico só para orientador, coordenação e ADMIN, e
 * para o estudante depois de FECHADA; relatórios nunca para supervisor/empresa.
 */
public record AvaliacaoResponse(
        Long estagioId,
        EstadoAvaliacao estado,
        LocalDate prazoFicha,
        LocalDate prazoRelatorio,
        LocalDate prazoIntercalar,
        boolean fichaSubmetida,
        RelatorioResponse relatorioFinal,
        RelatorioResponse relatorioIntercalar,
        List<CriterioResponse> criterios,
        BigDecimal h,
        BigDecimal notaFinal,
        /** Só para o orientador, a coordenação e o ADMIN, com a avaliação aberta: a nota com os pesos configurados (null se falta algo). */
        BigDecimal notaPrevista,
        ResultadoAvaliacao resultado,
        String motivoResultado,
        boolean semFicha,
        String parecer,
        BigDecimal horasValidadas,
        Instant fechadaEm,
        List<HistoricoAvaliacaoResponse> historico,
        /** Estágio externo registado depois de terminar: sem prazos; a ficha vem anexada ao relatório. */
        boolean semAcompanhamento) {
}
