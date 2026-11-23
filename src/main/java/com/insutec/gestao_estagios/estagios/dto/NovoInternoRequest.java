package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A coordenação cria um estágio interno (spec 2026-11-23, secção 2); as datas vêm no horário. */
public record NovoInternoRequest(
        @NotNull(message = "Escolha o estudante.") Long estudanteId,
        @NotNull(message = "Escolha o professor.") Long orientadorId,
        @NotBlank(message = "Indique o setor do INSUTEC.") @Size(max = 120, message = "O setor tem no máximo 120 caracteres.") String setor,
        @Valid @NotNull(message = "Indique o horário.") HorarioEstagio horario) {
}
