package com.insutec.gestao_estagios.candidaturas.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * prazoResposta: último dia para o estudante responder (opcional; por
 * omissão hoje + 5 dias). observacoes são internas.
 */
public record AprovarRequest(
        LocalDate prazoResposta,

        @Size(max = 2000, message = "As observações não podem exceder 2000 caracteres.")
        String observacoes
) {
}
