package com.insutec.gestao_estagios.apoio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DocumentoApoioRequest(
        @NotBlank(message = "Indique o título.")
        @Size(max = 150, message = "O título não pode exceder 150 caracteres.") String titulo,
        @Size(max = 500, message = "A descrição não pode exceder 500 caracteres.") String descricao,
        boolean paraEstudantes,
        boolean paraOrientadores,
        boolean paraSupervisores) {
}
