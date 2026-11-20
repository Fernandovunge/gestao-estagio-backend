package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RedefinirSenhaRequest(
        @NotBlank(message = "O link de redefinição é obrigatório.")
        @Size(max = 100, message = "O link de redefinição não é válido.")
        String token,
        @NotBlank(message = "É obrigatório informar a nova senha")
        String novaSenha
) {
}
