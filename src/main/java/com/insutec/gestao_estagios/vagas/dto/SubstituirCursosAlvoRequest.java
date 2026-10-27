package com.insutec.gestao_estagios.vagas.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Cursos a que a vaga se destina (substitui a lista anterior; vazia apaga). */
public record SubstituirCursosAlvoRequest(
        @NotNull(message = "A lista de cursos é obrigatória.")
        @Size(max = 30, message = "Pode indicar no máximo 30 cursos.")
        List<@NotNull Long> cursoIds
) {
}
