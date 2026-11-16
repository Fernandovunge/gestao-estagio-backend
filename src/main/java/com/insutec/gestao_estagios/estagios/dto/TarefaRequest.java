package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Uma tarefa (passo) de uma atividade; justificacao obrigatória depois de o plano estar formalizado. */
public record TarefaRequest(
        @NotBlank(message = "O título da tarefa é obrigatório.")
        @Size(max = 200, message = "O título da tarefa deve ter entre 3 e 200 caracteres.")
        @Pattern(regexp = "(?s)\\s*\\S.{1,198}\\S\\s*", message = "O título da tarefa deve ter entre 3 e 200 caracteres.") String titulo,
        @Size(max = 1000, message = "A justificação não pode exceder 1000 caracteres.") String justificacao) {
}
