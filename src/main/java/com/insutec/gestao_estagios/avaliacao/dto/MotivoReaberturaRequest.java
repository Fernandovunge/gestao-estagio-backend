package com.insutec.gestao_estagios.avaliacao.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MotivoReaberturaRequest(
        @NotBlank(message = "O motivo é obrigatório.")
        @Size(min = 10, max = 1000, message = "O motivo deve ter entre 10 e 1000 caracteres.") String motivo) {
}
