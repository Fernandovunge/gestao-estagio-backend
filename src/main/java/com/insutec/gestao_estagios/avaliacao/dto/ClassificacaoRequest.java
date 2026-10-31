package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.avaliacao.entity.CriterioRelatorio;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Map;

/** Critérios a)–g) (0 a 20, meios valores), comentários e parecer; aceita valores parciais. */
public record ClassificacaoRequest(
        Map<CriterioRelatorio, BigDecimal> criterios,
        Map<CriterioRelatorio, String> comentarios,
        @Size(max = 4000, message = "O parecer não pode exceder 4000 caracteres.") String parecer) {
}
