package com.insutec.gestao_estagios.supervisores.dto;

import jakarta.validation.constraints.Pattern;
import com.insutec.gestao_estagios.shared.validacao.Regras;

import com.insutec.gestao_estagios.shared.validacao.TelefoneValido;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A empresa corrige os dados de um supervisor seu (spec 2026-11-21). O email muda por pedido próprio. */
public record EditarSupervisorRequest(
        @NotBlank(message = "O nome completo é obrigatório.")
        @Size(max = 150, message = "O nome completo não pode exceder 150 caracteres.")
        @Pattern(regexp = Regras.NOME_PESSOA, message = Regras.MSG_NOME_PESSOA)
        String nomeCompleto,

        @Size(max = 120, message = "O cargo não pode exceder 120 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_CARGO)
        String cargo,

        @TelefoneValido
        String telefone,

        @Size(max = 100, message = "O departamento não pode exceder 100 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_DEPARTAMENTO)
        String departamento,

        @Size(max = 150, message = "A formação não pode exceder 150 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_FORMACAO)
        String formacao
) {
}
