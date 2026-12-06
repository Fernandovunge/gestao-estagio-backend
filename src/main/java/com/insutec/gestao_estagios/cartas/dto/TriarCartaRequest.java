package com.insutec.gestao_estagios.cartas.dto;

import jakarta.validation.constraints.NotNull;

public record TriarCartaRequest(@NotNull(message = "Escolha o orientador.") Long orientadorId) {
}
