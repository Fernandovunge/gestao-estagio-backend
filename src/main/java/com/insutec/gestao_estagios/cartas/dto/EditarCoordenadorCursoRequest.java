package com.insutec.gestao_estagios.cartas.dto;

import jakarta.validation.constraints.Pattern;
import com.insutec.gestao_estagios.shared.validacao.Regras;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record EditarCoordenadorCursoRequest(
        @Size(max = 30, message = "O título não pode exceder 30 caracteres.")
        String titulo,

        @NotBlank(message = "O cargo é obrigatório.")
        @Size(max = 150, message = "O cargo não pode exceder 150 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_CARGO)
        String cargo,

        @NotEmpty(message = "Escolha pelo menos um curso.")
        List<Long> cursoIds
) {
}
