package com.insutec.gestao_estagios.estagios.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A data de fim proposta (o mais tarde de «plano terminado» e «80 h») e as horas do plano do curso. */
public record PrevisaoInternoResponse(LocalDate dataFimProposta, BigDecimal horasPlano) {
}
