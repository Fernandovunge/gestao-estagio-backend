package com.insutec.gestao_estagios.estudantes.dto;

import jakarta.validation.constraints.Pattern;
import com.insutec.gestao_estagios.shared.validacao.Regras;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CompetenciaNivelRequest(
        @NotBlank(message = "O nome da competência é obrigatório.")
        @Size(max = 80, message = "O nome da competência não pode exceder 80 caracteres.")
        @Pattern(regexp = Regras.COMPETENCIA, message = Regras.MSG_COMPETENCIA)
        String nome,

        @NotNull(message = "O nível da competência é obrigatório.")
        @Min(value = 1, message = "O nível da competência deve estar entre 1 e 5.")
        @Max(value = 5, message = "O nível da competência deve estar entre 1 e 5.")
        Integer nivel
) {
}
