package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * "Pedir correções" (spec 2026-11-16 §6): observações obrigatórias (5–1000) e o prazo da nova versão; sem prazo,
 * fica o atual se ainda não passou.
 */
public record PedirCorrecoesRequest(
        @Size(max = 1000, message = "As observações não podem exceder 1000 caracteres.") String observacoes,
        LocalDate prazo) {
}
