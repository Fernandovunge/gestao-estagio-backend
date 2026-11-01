package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FaltaRequest(
        @NotBlank(message = "O motivo é obrigatório.")
        @Size(min = 5, max = 1000, message = "O motivo deve ter entre 5 e 1000 caracteres.") String motivo) {
}
