package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Preparação do estágio pela empresa (Fases 4 e 5). As horas semanais
 * deixaram de vir no pedido: são calculadas a partir do horário.
 */
public record PreparacaoRequest(
        @NotNull(message = "O supervisor é obrigatório.") Long supervisorId,
        @NotNull(message = "A data de início é obrigatória.") LocalDate dataInicio,
        @NotNull(message = "A data de fim é obrigatória.") LocalDate dataFim,
        @NotEmpty(message = "Indique pelo menos um dia de trabalho.") List<DayOfWeek> diasTrabalho,
        @NotNull(message = "A hora de entrada é obrigatória.") LocalTime horaEntrada,
        @NotNull(message = "A hora de saída é obrigatória.") LocalTime horaSaida,
        @Min(value = 0, message = "A pausa deve estar entre 0 e 180 minutos.")
        @Max(value = 180, message = "A pausa deve estar entre 0 e 180 minutos.") Integer pausaMinutos,
        @NotNull(message = "A modalidade é obrigatória.") Modalidade modalidade,
        List<DayOfWeek> diasPresenciais,
        @Valid LocalRequest local) {
}
