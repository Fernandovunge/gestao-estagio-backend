package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AlteracaoSenhaRequest (
        // Sem mínimo: a senha atual é comparada com a guardada, e contas
        // antigas podem ter senhas com menos de 8 caracteres.
        @NotBlank(message = "A senha atual é obrigatória.")
        @Size(max = 72, message = "A senha atual não pode exceder 72 caracteres.")
        String senhaAtual,
        @NotBlank(message = "É obrigatório informar a nova senha")
        String novaSenha
){
}
