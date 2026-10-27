package com.insutec.gestao_estagios.documentos.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ValidarLoteRequest(
        @NotEmpty(message = "Indique pelo menos um documento.")
        @Size(max = 100, message = "Pode validar no máximo 100 documentos de cada vez.")
        List<@NotNull Long> ids
) {
}
