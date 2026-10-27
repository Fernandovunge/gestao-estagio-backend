package com.insutec.gestao_estagios.vagas.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Lista completa das competências pedidas pela vaga (substitui a anterior; vazia apaga). */
public record SubstituirVagaCompetenciasRequest(
        @NotNull(message = "A lista de competências é obrigatória.")
        @Size(max = 30, message = "Pode indicar no máximo 30 competências.")
        List<@Valid @NotNull VagaCompetenciaRequest> competencias
) {
}
