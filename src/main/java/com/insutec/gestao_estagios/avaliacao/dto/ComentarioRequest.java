package com.insutec.gestao_estagios.avaliacao.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ComentarioRequest(
        @NotBlank(message = "O comentário é obrigatório.")
        @Size(min = 5, max = 2000, message = "O comentário deve ter entre 5 e 2000 caracteres.") String comentario) {
}
