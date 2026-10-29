package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RespostaRequest(
        @NotBlank(message = "A resposta é obrigatória.")
        @Size(min = 5, max = 1000, message = "A resposta deve ter entre 5 e 1000 caracteres.") String resposta) {
}
