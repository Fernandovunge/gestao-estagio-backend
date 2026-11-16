package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.Size;

/** Comentário opcional ao validar; obrigatório (5 a 1000) ao rejeitar. */
public record DecisaoAtividadeRequest(
        @Size(max = 1000, message = "O comentário não pode exceder 1000 caracteres.") String comentario) {
}
