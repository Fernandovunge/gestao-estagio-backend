package com.insutec.gestao_estagios.apoio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DocumentoApoioRequest(
        @NotBlank(message = "Indique o título.")
        @Size(max = 150, message = "O título não pode exceder 150 caracteres.") String titulo,
        @Size(max = 500, message = "A descrição não pode exceder 500 caracteres.") String descricao,
        Boolean paraEstudantes,
        Boolean paraOrientadores,
        Boolean paraSupervisores) {

    /** Os destinatários omitidos no JSON contam como "não". */
    public boolean estudantes() {
        return Boolean.TRUE.equals(paraEstudantes);
    }

    public boolean orientadores() {
        return Boolean.TRUE.equals(paraOrientadores);
    }

    public boolean supervisores() {
        return Boolean.TRUE.equals(paraSupervisores);
    }
}
