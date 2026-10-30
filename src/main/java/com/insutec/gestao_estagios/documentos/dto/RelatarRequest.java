package com.insutec.gestao_estagios.documentos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** O que o estudante diz estar errado num documento emitido pelo INSUTEC. */
public record RelatarRequest(
        @NotBlank(message = "Descreva a inconsistência.")
        @Size(max = 1000, message = "A descrição não pode exceder 1000 caracteres.")
        String mensagem
) {
}
