package com.insutec.gestao_estagios.vagas.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Editar uma vaga (os campos do criar). confirmarCriticas: a empresa já viu o aviso das alterações críticas. */
public record EditarVagaRequest(
        @NotBlank(message = "O título é obrigatório.")
        @Size(max = 180)
        String titulo,
        @NotBlank(message = "A descrição é obrigatória.")
        String descricao,
        String requisitos,
        @NotBlank(message = "A área de formação é obrigatória.")
        @Size(max = 120)
        String areaFormacao,
        @NotBlank(message = "A modalidade é obrigatória.")
        String modalidade,
        @Size(max = 180)
        String localizacao,
        @NotNull(message = "O número de vagas é obrigatório.")
        @Min(value = 1, message = "Deve existir pelo menos uma vaga.")
        @Max(value = 10000, message = "O número de vagas é demasiado elevado.")
        Integer numeroVagas,
        @NotNull(message = "A data-limite é obrigatória.")
        LocalDate dataLimiteCandidatura,
        Boolean confirmarCriticas
) {
}
