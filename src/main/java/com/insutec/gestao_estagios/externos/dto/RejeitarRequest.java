package com.insutec.gestao_estagios.externos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejeitarRequest(
        @NotBlank(message = "Indique o motivo da rejeição.")
        @Size(min = 10, max = 500, message = "O motivo deve ter entre 10 e 500 caracteres.") String motivo) {
}
