package com.insutec.gestao_estagios.documentos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RejeitarDocumentoRequest(
        @NotBlank(message = "Indique o motivo da rejeição.")
        @Size(min = 10, max = 500, message = "O motivo deve ter entre 10 e 500 caracteres.")
        String motivo,

        /** Ficheiro que a coordenação abriu (para detetar substituições). */
        @NotNull(message = "O id do ficheiro é obrigatório.")
        Long ficheiroId
) {
}
