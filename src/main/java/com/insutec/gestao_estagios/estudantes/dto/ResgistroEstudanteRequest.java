package com.insutec.gestao_estagios.estudantes.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResgistroEstudanteRequest(
        @NotBlank(message = "O nome completo é obrigatório.")
        @Size(max = 150, message = "O nome completo não pode exceder 150 caracteres.")
        String nomeCompleto,

        @NotBlank(message = "O email é obrigatório.")
        @Email(message = "O endereço de email não é válido.")
        @Size(max = 254, message = "O email não pode exceder 254 caracteres.")
        String email,

        @NotBlank(message = "O número de estudante é obrigatório.")
        @Size(max = 30, message = "O número de estudante não pode exceder 30 caracteres.")
        String numeroEstudante
) {
}
