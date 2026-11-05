package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** O mesmo orientador para vários estágios (coordenação). */
public record OrientadorLoteRequest(
        @NotEmpty(message = "Escolha pelo menos um estágio.")
        @Size(max = 50, message = "No máximo 50 estágios de cada vez.") List<Long> estagioIds,
        @NotNull(message = "O orientador é obrigatório.") Long orientadorId) {
}
