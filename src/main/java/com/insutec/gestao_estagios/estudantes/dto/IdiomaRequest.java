package com.insutec.gestao_estagios.estudantes.dto;

import com.insutec.gestao_estagios.estudantes.entity.NivelIdioma;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record IdiomaRequest(
        @NotBlank(message = "O idioma é obrigatório.")
        @Size(max = 60, message = "O idioma não pode exceder 60 caracteres.")
        String idioma,

        @NotNull(message = "O nível do idioma é obrigatório.")
        NivelIdioma nivel
) {
}
