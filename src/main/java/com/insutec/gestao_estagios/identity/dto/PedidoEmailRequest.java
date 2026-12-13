package com.insutec.gestao_estagios.identity.dto;

import jakarta.validation.constraints.Pattern;
import com.insutec.gestao_estagios.shared.validacao.Regras;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Quem gere a conta pede a mudança do email de entrada (spec 2026-11-21). */
public record PedidoEmailRequest(
        @NotBlank(message = "O email novo é obrigatório.")
        @Email(message = "O email novo não é válido.")
        @Size(max = 254, message = "O email é demasiado longo.")
        @Pattern(regexp = Regras.EMAIL_INICIO, message = Regras.MSG_EMAIL_INICIO)
        String emailNovo
) {
}
