package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** A mesma tarefa para vários estágios (uma em cada). */
public record TarefaLoteRequest(
        @NotEmpty(message = "Escolha pelo menos um estagiário.")
        @Size(max = 50, message = "No máximo 50 estágios de cada vez.") List<Long> estagioIds,
        @NotBlank(message = "O título é obrigatório.")
        @Size(min = 3, max = 150, message = "O título deve ter entre 3 e 150 caracteres.") String titulo,
        @Size(max = 2000, message = "A descrição não pode exceder 2000 caracteres.") String descricao,
        @NotNull(message = "A data prevista é obrigatória.") LocalDate dataPrevista) {

    public TarefaRequest tarefa() {
        return new TarefaRequest(titulo, descricao, dataPrevista);
    }
}
