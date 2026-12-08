package com.insutec.gestao_estagios.competencias.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Competência escrita à mão pela empresa, numa vaga. */
public record NovaCompetenciaRequest(
        @NotBlank(message = "O nome da competência é obrigatório.")
        @Size(max = 80, message = "O nome da competência não pode exceder 80 caracteres.")
        String nome) {
}
