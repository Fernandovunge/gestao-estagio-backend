package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmarEmailRequest(
        @NotBlank(message = "O link não é válido.")
        @Size(max = 100, message = "O link não é válido.")
        String token
) {
}
