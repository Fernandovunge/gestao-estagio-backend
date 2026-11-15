package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * O plano completo: as atividades existentes com id, as novas sem id; as que faltam são apagadas
 * (na preparação) ou canceladas com o motivo (depois do início).
 */
public record PlanoRequest(
        @NotNull(message = "Indique as atividades.")
        @Size(max = 100, message = "No máximo 100 atividades.") List<@Valid Item> atividades,
        @Size(max = 1000, message = "O motivo não pode exceder 1000 caracteres.") String motivo) {

    public record Item(
            Long id,
            @NotBlank(message = "O título da atividade é obrigatório.")
            @Size(min = 3, max = 150, message = "O título deve ter entre 3 e 150 caracteres.") String titulo,
            @Size(max = 2000, message = "A descrição não pode exceder 2000 caracteres.") String descricao,
            @NotNull(message = "O prazo é obrigatório.") LocalDate prazo) {
    }
}
