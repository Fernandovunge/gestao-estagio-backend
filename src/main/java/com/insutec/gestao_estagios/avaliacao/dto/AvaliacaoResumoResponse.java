package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.ResultadoAvaliacao;
import com.insutec.gestao_estagios.estagios.dto.Ref;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Linha da lista de avaliações (orientador e coordenação). */
public record AvaliacaoResumoResponse(
        Long estagioId,
        Ref estudante,
        String numeroEstudante,
        Ref empresa,
        EstadoAvaliacao estado,
        boolean fichaSubmetida,
        boolean relatorioEntregue,
        LocalDate prazoRelatorio,
        BigDecimal notaFinal,
        ResultadoAvaliacao resultado) {
}
