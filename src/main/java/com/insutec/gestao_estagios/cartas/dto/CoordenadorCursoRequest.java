package com.insutec.gestao_estagios.cartas.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Criar um coordenador de curso: a conta, como aparece na carta e os cursos que coordena. */
public record CoordenadorCursoRequest(
        @NotBlank(message = "O nome completo é obrigatório.")
        @Size(max = 150, message = "O nome completo não pode exceder 150 caracteres.")
        String nomeCompleto,

        @NotBlank(message = "O email é obrigatório.")
        @Email(message = "O endereço de email não é válido.")
        @Size(max = 254, message = "O email não pode exceder 254 caracteres.")
        String email,

        @Size(max = 30, message = "O título não pode exceder 30 caracteres.")
        String titulo,

        @NotBlank(message = "O cargo é obrigatório.")
        @Size(max = 150, message = "O cargo não pode exceder 150 caracteres.")
        String cargo,

        @NotEmpty(message = "Escolha pelo menos um curso.")
        List<Long> cursoIds
) {
}
