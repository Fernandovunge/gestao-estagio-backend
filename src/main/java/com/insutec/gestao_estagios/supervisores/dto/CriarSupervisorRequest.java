package com.insutec.gestao_estagios.supervisores.dto;

import jakarta.validation.constraints.Pattern;
import com.insutec.gestao_estagios.shared.validacao.Regras;
import com.insutec.gestao_estagios.shared.validacao.TelefoneValido;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CriarSupervisorRequest(
        @NotBlank(message = "O nome completo é obrigatório.")
        @Size(max = 150, message = "O nome completo não pode exceder 150 caracteres.")
        @Pattern(regexp = Regras.NOME_PESSOA, message = Regras.MSG_NOME_PESSOA)
        String nomeCompleto,

        @NotBlank(message = "O email é obrigatório.")
        @Email(message = "O endereço de email não é válido.")
        @Size(max = 254, message = "O email não pode exceder 254 caracteres.")
        @Pattern(regexp = Regras.EMAIL_INICIO, message = Regras.MSG_EMAIL_INICIO)
        String email,

        @Size(max = 120, message = "O cargo não pode exceder 120 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_CARGO)
        String cargo,

        @TelefoneValido
        String telefone
) {
}
