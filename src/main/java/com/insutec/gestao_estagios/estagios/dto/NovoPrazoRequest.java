package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record NovoPrazoRequest(
        @NotNull(message = "O prazo é obrigatório.") LocalDate prazo,
        @NotBlank(message = "Indique o motivo.")
        @Size(min = 5, max = 1000, message = "O motivo deve ter entre 5 e 1000 caracteres.") String motivo) {
}
