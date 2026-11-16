package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Plano Base (modelo) da empresa — spec 2026-11-16. Pode gravar-se incompleto (rascunho, etapa a etapa).
 * A ordem das fases e das atividades é a da lista. confirmarCriticas: a empresa já viu o aviso de que o plano
 * é mostrado em vagas com candidatos.
 */
public record PlanoModeloRequest(
        @NotBlank(message = "O nome é obrigatório.")
        @Size(max = 120, message = "O nome deve ter entre 3 e 120 caracteres.")
        @Pattern(regexp = "(?s)\\s*\\S.{1,118}\\S\\s*", message = "O nome deve ter entre 3 e 120 caracteres.") String nome,
        @Size(max = 1000, message = "A descrição não pode exceder 1000 caracteres.") String descricao,
        @Size(max = 120, message = "O departamento não pode exceder 120 caracteres.") String departamento,
        @Size(max = 200, message = "O regime não pode exceder 200 caracteres.") String regime,
        @Size(max = 1000, message = "O objetivo geral não pode exceder 1000 caracteres.") String objetivoGeral,
        @Size(max = 10, message = "No máximo 10 objetivos específicos.")
        List<@NotBlank(message = "Objetivo específico vazio.") @Size(max = 300, message = "Cada objetivo específico tem no máximo 300 caracteres.") String> objetivosEspecificos,
        List<@NotNull(message = "Curso em falta.") Long> cursoIds,
        @Size(max = 30, message = "No máximo 30 competências.")
        List<@NotBlank(message = "Competência vazia.") @Size(max = 100, message = "Cada competência tem no máximo 100 caracteres.") String> competencias,
        @Size(max = 12, message = "No máximo 12 fases.") List<@NotNull(message = "Fase em falta.") @Valid Fase> fases,
        @Size(max = 50, message = "No máximo 50 atividades.") List<@NotNull(message = "Atividade em falta.") @Valid Item> atividades,
        Boolean confirmarCriticas) {

    /** Pedido antigo (só nome, descrição e atividades) — continua aceite. */
    public PlanoModeloRequest(String nome, String descricao, List<Item> atividades) {
        this(nome, descricao, null, null, null, null, null, null, null, atividades, null);
    }

    /** chave: identificador escolhido pelo cliente para ligar atividades a fases (novas ou existentes). */
    public record Fase(
            String chave,
            @NotBlank(message = "O nome da fase é obrigatório.")
            @Size(max = 120, message = "O nome da fase não pode exceder 120 caracteres.") String nome,
            @Size(max = 500, message = "A finalidade não pode exceder 500 caracteres.") String finalidade) {
    }

    /** diaPrazo e diaInicio: 1 = dia de início do estágio. */
    public record Item(
            @NotBlank(message = "O título da atividade é obrigatório.")
            @Size(max = 150, message = "O título deve ter entre 3 e 150 caracteres.")
            @Pattern(regexp = PlanoRequest.TITULO, message = "O título deve ter entre 3 e 150 caracteres.") String titulo,
            @Size(max = 2000, message = "A descrição não pode exceder 2000 caracteres.") String descricao,
            String faseChave,
            @Size(max = 10, message = "O código não pode exceder 10 caracteres.") String codigo,
            @Size(max = 500, message = "O objetivo não pode exceder 500 caracteres.") String objetivo,
            @Size(max = 20, message = "No máximo 20 competências por atividade.")
            List<@NotBlank(message = "Competência vazia.") @Size(max = 100, message = "Cada competência tem no máximo 100 caracteres.") String> competencias,
            @Size(max = 2000, message = "As orientações não podem exceder 2000 caracteres.") String orientacoes,
            @Min(value = 1, message = "O dia de início deve estar entre 1 e 366.")
            @Max(value = 366, message = "O dia de início deve estar entre 1 e 366.") Integer diaInicio,
            @Min(value = 1, message = "O dia do prazo deve estar entre 1 e 366.")
            @Max(value = 366, message = "O dia do prazo deve estar entre 1 e 366.") int diaPrazo,
            @Size(max = 120, message = "O responsável não pode exceder 120 caracteres.") String responsavel,
            @Size(max = 500, message = "O resultado esperado não pode exceder 500 caracteres.") String resultadoEsperado,
            @Size(max = 500, message = "O critério de conclusão não pode exceder 500 caracteres.") String criterioConclusao,
            @Size(max = 300, message = "A evidência não pode exceder 300 caracteres.") String evidencia) {

        /** Item antigo (título, descrição e prazo). */
        public Item(String titulo, String descricao, int diaPrazo) {
            this(titulo, descricao, null, null, null, null, null, null, diaPrazo, null, null, null, null);
        }
    }
}
