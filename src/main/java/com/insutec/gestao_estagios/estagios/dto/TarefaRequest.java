package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record TarefaRequest(
        @NotBlank(message = "O título é obrigatório.")
        @Size(min = 3, max = 150, message = "O título deve ter entre 3 e 150 caracteres.") String titulo,
        @Size(max = 2000, message = "A descrição não pode exceder 2000 caracteres.") String descricao,
        @NotNull(message = "A data prevista é obrigatória.") LocalDate dataPrevista) {
}
