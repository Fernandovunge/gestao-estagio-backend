package com.insutec.gestao_estagios.candidaturas.dto;

import jakarta.validation.constraints.Size;

/** observacoes são internas: o estudante não as vê. */
public record DecisaoRequest(
        @Size(max = 2000, message = "As observações não podem exceder 2000 caracteres.")
        String observacoes
) {
}
