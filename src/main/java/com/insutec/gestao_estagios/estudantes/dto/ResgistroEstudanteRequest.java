package com.insutec.gestao_estagios.estudantes.dto;

import jakarta.validation.constraints.Pattern;
import com.insutec.gestao_estagios.estudantes.entity.Turno;
import com.insutec.gestao_estagios.shared.validacao.BiValido;
import com.insutec.gestao_estagios.shared.validacao.Regras;
import com.insutec.gestao_estagios.shared.validacao.TelefoneValido;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResgistroEstudanteRequest(
        @NotBlank(message = "O nome completo é obrigatório.")
        @Size(max = 150, message = "O nome completo não pode exceder 150 caracteres.")
        @Pattern(regexp = Regras.NOME_PESSOA, message = Regras.MSG_NOME_PESSOA)
        String nomeCompleto,

        @NotBlank(message = "O email é obrigatório.")
        @Email(message = "O endereço de email não é válido.")
        @Size(max = 254, message = "O email não pode exceder 254 caracteres.")
        @Pattern(regexp = Regras.EMAIL_INICIO, message = Regras.MSG_EMAIL_INICIO)
        String email,

        @NotBlank(message = "O número de estudante é obrigatório.")
        @Size(max = 30, message = "O número de estudante não pode exceder 30 caracteres.")
        @Pattern(regexp = Regras.NUMERO_ESTUDANTE, message = Regras.MSG_NUMERO_ESTUDANTE)
        String numeroEstudante,

        Long cursoId,

        @Min(value = 1, message = "O ano curricular deve estar entre 1 e 6.")
        @Max(value = 6, message = "O ano curricular deve estar entre 1 e 6.")
        Short anoCurricular,

        // Opcionais (2026-12-22): os mesmos dados que a edição, para não ter de os pôr depois. Em branco ficam vazios.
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
