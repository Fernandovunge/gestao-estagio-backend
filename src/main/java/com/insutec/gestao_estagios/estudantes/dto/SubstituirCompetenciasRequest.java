package com.insutec.gestao_estagios.estudantes.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record SubstituirCompetenciasRequest(
        @NotNull(message = "A lista de competências é obrigatória.")
        List<@Valid @NotNull CompetenciaNivelRequest> competencias
) {
}
