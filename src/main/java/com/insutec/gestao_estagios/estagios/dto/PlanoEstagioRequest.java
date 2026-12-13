package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.Pattern;
import com.insutec.gestao_estagios.shared.validacao.Regras;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Cabeçalho do plano de um estágio (spec 2026-11-16 §4): enquadramento, objetivos, competências e fases.
 * Fases com id são mantidas/alteradas, sem id são novas, as que faltam são apagadas (as atividades ficam em "Geral").
 * justificacao: obrigatória depois de o plano estar formalizado (5–1000).
 */
public record PlanoEstagioRequest(
        @Size(max = 120, message = "O departamento não pode exceder 120 caracteres.") @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_DEPARTAMENTO) String departamento,
        @Size(max = 200, message = "O regime não pode exceder 200 caracteres.") String regime,
        @Size(max = 1000, message = "O objetivo geral não pode exceder 1000 caracteres.") String objetivoGeral,
        @Size(max = 10, message = "No máximo 10 objetivos específicos.")
        List<@NotBlank(message = "Objetivo específico vazio.") @Size(max = 300, message = "Cada objetivo específico tem no máximo 300 caracteres.") String> objetivosEspecificos,
        @Size(max = 30, message = "No máximo 30 competências.")
        List<@NotBlank(message = "Competência vazia.") @Size(max = 100, message = "Cada competência tem no máximo 100 caracteres.") String> competencias,
        @Size(max = 12, message = "No máximo 12 fases.") List<@NotNull(message = "Fase em falta.") @Valid Fase> fases,
        @Size(max = 1000, message = "A justificação não pode exceder 1000 caracteres.") String justificacao) {

    public record Fase(
            Long id,
            @NotBlank(message = "O nome da fase é obrigatório.")
            @Size(max = 120, message = "O nome da fase não pode exceder 120 caracteres.") String nome,
            @Size(max = 500, message = "A finalidade não pode exceder 500 caracteres.") String finalidade) {
    }
}
