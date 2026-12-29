package com.insutec.gestao_estagios.instituicao.dto;

import com.insutec.gestao_estagios.shared.validacao.TelefoneValido;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Os contactos da instituição, que a coordenação muda; todos opcionais (vazio apaga). */
public record ContactosInstituicao(
        @Email(message = "Indique um email válido.")
        @Pattern(regexp = "\\s*|\\s*[A-Za-z].*", message = "O email tem de começar por uma letra.")
        @Size(max = 254, message = "O email pode ter até 254 caracteres.")
        String email,
        @TelefoneValido
        String telefone,
        @Size(max = 200, message = "A morada pode ter até 200 caracteres.")
        String morada
) {
}
