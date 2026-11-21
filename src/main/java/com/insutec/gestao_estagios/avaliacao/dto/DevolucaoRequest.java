package com.insutec.gestao_estagios.avaliacao.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** O orientador devolve o relatório de um estágio sem acompanhamento (spec 2026-11-21). */
public record DevolucaoRequest(
        @NotBlank(message = "Indique o motivo da devolução.")
        @Size(min = 10, max = 500, message = "O motivo tem de ter entre 10 e 500 caracteres.") String motivo) {
}
