package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

public record PreparacaoRequest(
        @NotNull(message = "O supervisor é obrigatório.") Long supervisorId,
        @NotNull(message = "A data de início é obrigatória.") LocalDate dataInicio,
        @NotNull(message = "A data de fim é obrigatória.") LocalDate dataFim,
        @NotNull(message = "As horas semanais são obrigatórias.")
        @Min(value = 4, message = "As horas semanais devem estar entre 4 e 40.")
        @Max(value = 40, message = "As horas semanais devem estar entre 4 e 40.") Integer horasSemanais,
        @NotEmpty(message = "Indique pelo menos um dia de trabalho.") List<DayOfWeek> diasTrabalho) {
}
