package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AtivarContaRequest(
        @NotBlank(message = "O tken é obrigatorio")
        String token,
        @NotBlank(message = "Informe a senha que deseja usar")
        @Size(min = 8, max = 72, message = "A senha deve conter entre 8 a 72 caracteres")
        String definirSenha
) {
}
