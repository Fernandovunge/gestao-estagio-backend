package com.insutec.gestao_estagios.estudantes.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AtualizarEstudanteRequest(
        @NotBlank(message = "O nome completo é obrigatório")
        @Size(max = 150, message = "O nome completo não pode exceder 150 caracteres.")
        String nomeCompleto,

        @NotBlank(message = "O e-mail é obrigatório.")
        @Email(message = "O e-mail informado não é válido.")
        @Size(max = 254, message = "O e-mail é demasiado longo.")
        String email,

        Long cursoId,

        @Min(value = 1, message = "O ano curricular deve estar entre 1 e 6.")
        @Max(value = 6, message = "O ano curricular deve estar entre 1 e 6.")
        Short anoCurricular
) {
}
