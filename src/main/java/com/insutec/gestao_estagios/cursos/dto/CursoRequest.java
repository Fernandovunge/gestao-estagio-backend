package com.insutec.gestao_estagios.cursos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CursoRequest(
        @NotBlank(message = "O nome do curso é obrigatório.")
        @Size(max = 150, message = "O nome do curso não pode exceder 150 caracteres.")
        String nome,

        @Size(max = 20, message = "A sigla não pode exceder 20 caracteres.")
        String sigla
) {
}
