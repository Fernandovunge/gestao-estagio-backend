package com.insutec.gestao_estagios.instituicao.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Definições da instituição usadas pelo painel da coordenação. null = sem limite. */
public record DefinicoesInstituicao(
        @Min(value = 1, message = "O máximo de estagiários por orientador tem de estar entre 1 e 99.")
        @Max(value = 99, message = "O máximo de estagiários por orientador tem de estar entre 1 e 99.")
        Integer limiteEstagiariosOrientador
) {
}
