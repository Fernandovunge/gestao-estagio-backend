package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AlteracaoSenhaRequest (
        @NotBlank(message = "Asenha atual é obrigatória")
        @Size(min=8, max = 72, message = "A senha atual não pode exceder 72 caracteres")
        String senhaAtual,
        @NotBlank(message = "É obrigatório informar a nova senha")
        @Size(min = 8, max = 72, message = "Uma senha válida deve conter entre 8 a 72 caracteres.")
        String novaSenha
){
}
