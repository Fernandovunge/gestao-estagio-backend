package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotNull;

public record OrientadorRequest(@NotNull(message = "O orientador é obrigatório.") Long orientadorId) {
}
