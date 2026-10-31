package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.avaliacao.entity.CriterioRelatorio;

import java.math.BigDecimal;

public record CriterioResponse(CriterioRelatorio criterio, BigDecimal nota, String comentario) {
}
