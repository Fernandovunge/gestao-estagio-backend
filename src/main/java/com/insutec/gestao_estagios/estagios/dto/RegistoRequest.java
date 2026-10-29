package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Num PUT a data não muda (é ignorada). */
public record RegistoRequest(
        @NotNull(message = "A data é obrigatória.") LocalDate data,
        @NotBlank(message = "Descreva as atividades do dia.")
        @Size(min = 10, max = 2000, message = "As atividades devem ter entre 10 e 2000 caracteres.") String atividades,
        @NotNull(message = "As horas são obrigatórias.")
        @DecimalMin(value = "0.5", message = "As horas devem estar entre 0,5 e 12.")
        @DecimalMax(value = "12", message = "As horas devem estar entre 0,5 e 12.") BigDecimal horas,
        List<Long> tarefaIds) {
}
