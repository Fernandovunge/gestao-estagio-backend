package com.insutec.gestao_estagios.empresas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AtivarContaEmpresaRequest(
        @NotBlank(message = "O token de ativação é obrigatório.")
        String token,

        @NotBlank(message = "A nova senha é obrigatória.")
        @Size(min = 8, max = 72, message = "A senha deve conter entre 8 a 72 caracteres.")
        String novaSenha
) {
}
