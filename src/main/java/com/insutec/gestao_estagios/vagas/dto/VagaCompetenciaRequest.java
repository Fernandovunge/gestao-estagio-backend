package com.insutec.gestao_estagios.vagas.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record VagaCompetenciaRequest(
        @NotNull(message = "A competência é obrigatória.")
        Long competenciaId,

        boolean obrigatoria,

        @Min(value = 1, message = "O nível mínimo deve estar entre 1 e 5.")
        @Max(value = 5, message = "O nível mínimo deve estar entre 1 e 5.")
        int nivelMinimo
) {
}
