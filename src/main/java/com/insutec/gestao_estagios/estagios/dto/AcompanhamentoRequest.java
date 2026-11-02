package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/** Dias e horas em que o orientador acompanha um estágio externo. */
public record AcompanhamentoRequest(
        @NotEmpty(message = "Indique pelo menos um dia de acompanhamento.")
        List<@NotNull(message = "Os dias de acompanhamento não podem estar vazios.") DayOfWeek> dias,
        @NotNull(message = "A hora de início é obrigatória.") LocalTime inicio,
        @NotNull(message = "A hora de fim é obrigatória.") LocalTime fim) {
}
