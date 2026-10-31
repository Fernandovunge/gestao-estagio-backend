package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

/** pausaMinutos null → 60. */
public record HorarioRequest(
        @NotNull(message = "A hora de entrada é obrigatória.") LocalTime horaEntrada,
        @NotNull(message = "A hora de saída é obrigatória.") LocalTime horaSaida,
        @Min(value = 0, message = "A pausa deve estar entre 0 e 180 minutos.")
        @Max(value = 180, message = "A pausa deve estar entre 0 e 180 minutos.") Integer pausaMinutos) {
}
