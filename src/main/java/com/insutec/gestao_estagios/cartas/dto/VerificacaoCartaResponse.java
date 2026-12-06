package com.insutec.gestao_estagios.cartas.dto;

import java.time.LocalDate;

/**
 * O que a página pública mostra sobre uma carta (spec 2026-12-06, secção 7): só o necessário para a confirmar.
 * {@code estado}: VALIDA, ANULADA ou EXPIRADA.
 */
public record VerificacaoCartaResponse(String numero, String estado, String entidade, String destinatario, String estudante, String curso,
                                       LocalDate emitidaEm, LocalDate validaAte, Signatario signatario) {

    public record Signatario(String titulo, String nome, String cargo) {
    }
}
