package com.insutec.gestao_estagios.cursos.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** O plano do curso inteiro: substitui o que houver (spec 2026-11-23, secção 1). */
public record PlanoCursoRequest(@Valid @NotNull List<Modulo> modulos) {

    public record Modulo(
            @NotBlank(message = "Indique o nome do módulo.") @Size(max = 120) String nome,
            @Size(max = 500, message = "O objetivo do módulo tem no máximo 500 caracteres.") String objetivo,
            @NotNull(message = "Indique as horas do módulo.")
            @DecimalMin(value = "0.5", message = "As horas do módulo têm de ser pelo menos 0,5.")
            @Digits(integer = 4, fraction = 1, message = "As horas do módulo vão de meia em meia hora.") BigDecimal horas,
            @Valid List<AtividadeItem> atividades) {
    }

    public record AtividadeItem(
            @NotBlank(message = "Indique o título da atividade.") @Size(max = 200) String titulo,
            @Size(max = 2000) String descricao) {
    }
}
