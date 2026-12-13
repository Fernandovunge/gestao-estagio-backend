package com.insutec.gestao_estagios.identity.dto;

import com.insutec.gestao_estagios.shared.validacao.Regras;

import com.insutec.gestao_estagios.shared.validacao.TelefoneValido;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Os dados não críticos que cada conta mantém (spec 2026-11-21). Nome, email, BI, turma, departamento e área não
 * existem aqui: quem gere a conta é que os muda. {@code formacao} só para o supervisor; a emergência só para o estudante.
 */
public record MeusDadosRequest(
        @TelefoneValido
        String telefone,

        @Size(max = 150, message = "A formação não pode exceder 150 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_FORMACAO)
        String formacao,

        @Size(max = 150, message = "O nome do contacto de emergência não pode exceder 150 caracteres.")
        @Pattern(regexp = Regras.NOME_PESSOA_OPCIONAL, message = Regras.MSG_NOME_PESSOA)
        String emergenciaNome,

        @Size(max = 50, message = "O parentesco não pode exceder 50 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_PARENTESCO)
        String emergenciaParentesco,

        @TelefoneValido
        String emergenciaTelefone
) {
}
