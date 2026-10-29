package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** registoId opcional; ao editar é ignorado. */
public record ObservacaoRequest(
        @NotBlank(message = "O texto é obrigatório.")
        @Size(min = 3, max = 2000, message = "O texto deve ter entre 3 e 2000 caracteres.") String texto,
        Long registoId) {
}
