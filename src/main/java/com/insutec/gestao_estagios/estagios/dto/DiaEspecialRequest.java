package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record DiaEspecialRequest(
        @NotNull(message = "A data é obrigatória.") LocalDate data,
        @NotNull(message = "O tipo é obrigatório.") TipoDiaEspecial tipo,
        @Size(max = 500, message = "A nota não pode exceder 500 caracteres.") String nota) {
}
