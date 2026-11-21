package com.insutec.gestao_estagios.orientadores.dto;

import com.insutec.gestao_estagios.shared.validacao.TelefoneValido;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A coordenação corrige os dados de um orientador da sua instituição (spec 2026-11-21). */
public record EditarOrientadorRequest(
        @NotBlank(message = "O nome completo é obrigatório.")
        @Size(max = 150, message = "O nome completo não pode exceder 150 caracteres.")
        String nomeCompleto,

        @TelefoneValido
        String telefone,

        @Size(max = 150, message = "A área de especialidade não pode exceder 150 caracteres.")
        String areaEspecialidade
) {
}
