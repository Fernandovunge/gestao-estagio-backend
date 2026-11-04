package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RedefinirSenhaRequest(
        @NotBlank(message = "O link de redefinição é obrigatório.")
        @Size(max = 100, message = "O link de redefinição não é válido.")
        String token,
        @NotBlank(message = "É obrigatório informar a nova senha")
        @Size(min = 8, max = 72, message = "Uma senha válida deve conter entre 8 a 72 caracteres.")
        String novaSenha
) {
}
