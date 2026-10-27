package com.insutec.gestao_estagios.candidaturas.dto;

import jakarta.validation.constraints.Size;

public record CandidatarRequest(
        @Size(max = 2000, message = "A mensagem não pode exceder 2000 caracteres.")
        String mensagem
) {
}
