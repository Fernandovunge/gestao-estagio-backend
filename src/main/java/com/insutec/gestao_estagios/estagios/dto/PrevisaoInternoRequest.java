package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Para propor a data de fim antes de criar: o estudante (pelo curso), o início e o horário. */
public record PrevisaoInternoRequest(
        @NotNull(message = "Escolha o estudante.") Long estudanteId,
        @NotNull(message = "A data de início é obrigatória.") LocalDate dataInicio,
        @NotEmpty(message = "Indique pelo menos um dia de trabalho.") List<DayOfWeek> diasTrabalho,
        @NotNull(message = "A hora de entrada é obrigatória.") LocalTime horaEntrada,
        @NotNull(message = "A hora de saída é obrigatória.") LocalTime horaSaida,
        @Min(value = 0, message = "A pausa deve estar entre 0 e 180 minutos.")
        @Max(value = 180, message = "A pausa deve estar entre 0 e 180 minutos.") Integer pausaMinutos) {
}
