package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "O identificador é obrigatório.")
        @Size(max = 254, message = "O identificador é demasiado longo.")
        String identificador,

        @NotBlank(message = "A senha é obrigatória.")
        @Size(max = 72, message = "A senha não pode exceder 72 caracteres.")
        String senha) {
}
