package com.insutec.gestao_estagios.documentos.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Cada item indica o documento e o ficheiro que a coordenação abriu:
 * se o estudante o substituiu entretanto, o documento não é validado.
 */
public record ValidarLoteRequest(
        @NotEmpty(message = "Indique pelo menos um documento.")
        @Size(max = 100, message = "Pode validar no máximo 100 documentos de cada vez.")
        List<@Valid @NotNull Item> documentos
) {
    public record Item(
            @NotNull(message = "O id do documento é obrigatório.") Long id,
            @NotNull(message = "O id do ficheiro é obrigatório.") Long ficheiroId) {
    }
}
