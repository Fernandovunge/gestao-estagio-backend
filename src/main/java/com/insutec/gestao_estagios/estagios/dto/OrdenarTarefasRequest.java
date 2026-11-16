package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Todas as tarefas da atividade, pela nova ordem. */
public record OrdenarTarefasRequest(
        @NotNull(message = "Indique as tarefas.") List<@NotNull Long> ids,
        @Size(max = 1000, message = "A justificação não pode exceder 1000 caracteres.") String justificacao) {
}
