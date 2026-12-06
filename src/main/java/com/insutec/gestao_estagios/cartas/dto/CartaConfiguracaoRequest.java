package com.insutec.gestao_estagios.cartas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CartaConfiguracaoRequest(
        @NotBlank(message = "O texto da carta é obrigatório.")
        @Size(max = 8000, message = "O texto da carta não pode exceder 8000 caracteres.")
        String texto) {
}
