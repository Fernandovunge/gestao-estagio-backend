package com.insutec.gestao_estagios.estagios.eventos;

/** Registo diário devolvido (falta = false) ou marcado como falta (falta = true). */
public record RegistoAvaliado(Long registoId, boolean falta, Long autorId) {
}
