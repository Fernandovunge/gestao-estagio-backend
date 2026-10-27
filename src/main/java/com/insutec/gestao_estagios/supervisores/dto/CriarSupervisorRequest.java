package com.insutec.gestao_estagios.supervisores.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CriarSupervisorRequest(
        @NotBlank(message = "O nome completo é obrigatório.")
        @Size(max = 150, message = "O nome completo não pode exceder 150 caracteres.")
        String nomeCompleto,

        @NotBlank(message = "O email é obrigatório.")
        @Email(message = "O endereço de email não é válido.")
        @Size(max = 254, message = "O email não pode exceder 254 caracteres.")
        String email,

        @Size(max = 120, message = "O cargo não pode exceder 120 caracteres.")
        String cargo,

        @Size(max = 30, message = "O telefone não pode exceder 30 caracteres.")
        String telefone
) {
}
