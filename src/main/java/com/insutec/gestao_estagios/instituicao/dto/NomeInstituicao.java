package com.insutec.gestao_estagios.instituicao.dto;

import com.insutec.gestao_estagios.shared.validacao.Regras;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** O nome e a sigla da instituição, que só o admin muda: saem em todas as cartas e relatórios. */
public record NomeInstituicao(
        @NotBlank(message = "Escreva o nome da instituição.")
        @Size(max = 150, message = "O nome da instituição pode ter até 150 caracteres.")
        @Pattern(regexp = Regras.TEXTO_LETRAS, message = "O nome da instituição só pode ter letras, sem algarismos.")
        String nome,
        @NotBlank(message = "Escreva a sigla da instituição.")
        @Size(max = 30, message = "A sigla pode ter até 30 caracteres.")
        @Pattern(regexp = "\\s*|\\s*\\p{L}+\\s*", message = "A sigla só pode ter letras (ex.: INSUTEC).")
        String sigla
) {
}
