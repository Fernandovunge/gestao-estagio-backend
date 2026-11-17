package com.insutec.gestao_estagios.estagios.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * O plano completo: as atividades existentes com id, as novas sem id; as que faltam são apagadas
 * (na preparação) ou canceladas (depois do início). motivo é a justificação (aceita também "justificacao"):
 * obrigatória para qualquer alteração depois de o plano estar formalizado (spec 2026-11-16 §4).
 */
public record PlanoRequest(
        @NotNull(message = "Indique as atividades.")
        @Size(max = 100, message = "No máximo 100 atividades.") List<@NotNull(message = "Atividade em falta.") @Valid Item> atividades,
        @JsonAlias("justificacao")
        @Size(max = 1000, message = "A justificação não pode exceder 1000 caracteres.") String motivo) {

    /** De 3 a 150 caracteres sem contar os espaços à volta. */
    static final String TITULO = "(?s)\\s*\\S.{1,148}\\S\\s*";

    /** codigo null mantém o atual (ou A01, A02… numa atividade nova); competencias null = nenhuma. */
    public record Item(
            Long id,
            @NotBlank(message = "O título da atividade é obrigatório.")
            @Size(max = 150, message = "O título deve ter entre 3 e 150 caracteres.")
            @Pattern(regexp = TITULO, message = "O título deve ter entre 3 e 150 caracteres.") String titulo,
            @Size(max = 2000, message = "A descrição não pode exceder 2000 caracteres.") String descricao,
            @NotNull(message = "O prazo é obrigatório.") LocalDate prazo,
            Long faseId,
            @Size(max = 10, message = "O código não pode exceder 10 caracteres.") String codigo,
            @Size(max = 500, message = "O objetivo não pode exceder 500 caracteres.") String objetivo,
            @Size(max = 20, message = "No máximo 20 competências por atividade.")
            List<@NotBlank(message = "Competência vazia.") @Size(max = 100, message = "Cada competência tem no máximo 100 caracteres.") String> competencias,
            @Size(max = 2000, message = "As orientações não podem exceder 2000 caracteres.") String orientacoes,
            LocalDate dataInicioPrevista,
            @Size(max = 120, message = "O responsável não pode exceder 120 caracteres.") String responsavel,
            @Size(max = 500, message = "O resultado esperado não pode exceder 500 caracteres.") String resultadoEsperado,
            @Size(max = 500, message = "O critério de conclusão não pode exceder 500 caracteres.") String criterioConclusao,
            @Size(max = 300, message = "A evidência não pode exceder 300 caracteres.") String evidencia) {

        /** Item antigo (sem os campos de 2026-11-16). */
        public Item(Long id, String titulo, String descricao, LocalDate prazo) {
            this(id, titulo, descricao, prazo, null, null, null, null, null, null, null, null, null, null);
        }
    }
}
