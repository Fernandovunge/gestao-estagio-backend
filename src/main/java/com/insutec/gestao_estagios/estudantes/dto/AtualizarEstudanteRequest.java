package com.insutec.gestao_estagios.estudantes.dto;

import com.insutec.gestao_estagios.shared.validacao.Regras;

import com.insutec.gestao_estagios.estudantes.entity.Turno;
import com.insutec.gestao_estagios.shared.validacao.BiValido;
import com.insutec.gestao_estagios.shared.validacao.TelefoneValido;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A coordenação (ou o ADMIN) atualiza um estudante (spec 2026-11-21). O email de entrada já não muda aqui: passa pelo
 * pedido de alteração confirmado por link. O n.º de estudante é fixo.
 */
public record AtualizarEstudanteRequest(
        @NotBlank(message = "O nome completo é obrigatório")
        @Size(max = 150, message = "O nome completo não pode exceder 150 caracteres.")
        @Pattern(regexp = Regras.NOME_PESSOA, message = Regras.MSG_NOME_PESSOA)
        String nomeCompleto,

        Long cursoId,

        @Min(value = 1, message = "O ano curricular deve estar entre 1 e 6.")
        @Max(value = 6, message = "O ano curricular deve estar entre 1 e 6.")
        Short anoCurricular,

        @TelefoneValido
        String telefone,

        @BiValido
        String numeroBi,

        @Size(max = 30, message = "A turma não pode exceder 30 caracteres.")
        @Pattern(regexp = Regras.TURMA, message = Regras.MSG_TURMA)
        String turma,

        Turno turno,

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
