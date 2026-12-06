package com.insutec.gestao_estagios.cartas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MotivoCartaRequest(
        @NotBlank(message = "Indique o motivo.")
        @Size(max = 500, message = "O motivo não pode exceder 500 caracteres.")
        String motivo) {
}
