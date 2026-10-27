package com.insutec.gestao_estagios.estudantes.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AtualizarEstudanteRequest(
        @NotBlank(message = "O nome completo é obrigatório")
        @Size(max = 150, message = " O nome completo não pode exceder até 150 caracteres.")
        String nomeCompleto,
        @NotBlank(message = "O e-mail é obrigatório.")
        @Email(message = "O e-mail informado não é válido.")
        @Size(max = 254, message = "O e-mail é demasiado longo.")
        String email
) {
}
