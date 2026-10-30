package com.insutec.gestao_estagios.documentos.dto;

import jakarta.validation.constraints.NotNull;

/** O PDF que o estudante abriu e confirma (se entretanto foi substituído, a confirmação não se aplica). */
public record ConfirmarRequest(
        @NotNull(message = "Indique o ficheiro que abriu.")
        Long ficheiroId
) {
}
