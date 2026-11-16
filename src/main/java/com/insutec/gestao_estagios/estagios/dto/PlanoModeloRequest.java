package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Modelo de plano da empresa; a ordem das atividades é a da lista. */
public record PlanoModeloRequest(
        @NotBlank(message = "O nome é obrigatório.")
        @Size(max = 120, message = "O nome deve ter entre 3 e 120 caracteres.")
        @Pattern(regexp = "(?s)\\s*\\S.{1,118}\\S\\s*", message = "O nome deve ter entre 3 e 120 caracteres.") String nome,
        @Size(max = 1000, message = "A descrição não pode exceder 1000 caracteres.") String descricao,
        @NotEmpty(message = "Indique pelo menos uma atividade.")
        @Size(max = 50, message = "No máximo 50 atividades.") List<@NotNull(message = "Atividade em falta.") @Valid Item> atividades) {

    /** diaPrazo: 1 = dia de início do estágio. */
    public record Item(
            @NotBlank(message = "O título da atividade é obrigatório.")
            @Size(max = 150, message = "O título deve ter entre 3 e 150 caracteres.")
            @Pattern(regexp = PlanoRequest.TITULO, message = "O título deve ter entre 3 e 150 caracteres.") String titulo,
            @Size(max = 2000, message = "A descrição não pode exceder 2000 caracteres.") String descricao,
            @Min(value = 1, message = "O dia do prazo deve estar entre 1 e 366.")
            @Max(value = 366, message = "O dia do prazo deve estar entre 1 e 366.") int diaPrazo) {
    }
}
