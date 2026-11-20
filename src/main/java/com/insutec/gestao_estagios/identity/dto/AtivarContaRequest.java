package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.NotBlank;

public record AtivarContaRequest(
        @NotBlank(message = "O tken é obrigatorio")
        String token,
        @NotBlank(message = "Informe a senha que deseja usar")
        String definirSenha
) {
}
