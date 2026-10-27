package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegistrarUsuarioRequest(
        @NotBlank(message = "O nome completo é obrigatorio")
        @Size(max = 150, message = "O nome deve conter no máximo 150 caracteres.")
        String nomeCompleto,

        @NotBlank(message = "O email é obrigatorio")
        @Email(message = "O email é invalido")
        @Size(max = 254, message = "O email deve conter no máximo até 254 caracteres.")
        String email,
        @NotBlank(message = "A senha é obrigatória")
        @Size(min = 6, max = 72, message = "A senha deve conter entre 8 á 72 caracteres.")
        String senha) {
}
