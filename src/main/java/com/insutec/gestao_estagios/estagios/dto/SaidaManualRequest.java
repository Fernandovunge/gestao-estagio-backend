package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;
import java.util.List;

/** Saída esquecida: hora escrita à mão (fica o aviso SAIDA_MANUAL). */
public record SaidaManualRequest(
        @NotNull(message = "A hora de saída é obrigatória.") LocalTime horaSaida,
        @NotBlank(message = "Descreva as atividades do dia.")
        @Size(min = 10, max = 2000, message = "As atividades devem ter entre 10 e 2000 caracteres.") String atividades,
        List<Long> tarefaIds) {
}
