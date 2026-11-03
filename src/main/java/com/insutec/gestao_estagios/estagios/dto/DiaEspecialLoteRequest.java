package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** O mesmo dia especial (feriado, dispensa…) para vários estágios. */
public record DiaEspecialLoteRequest(
        @NotEmpty(message = "Escolha pelo menos um estagiário.")
        @Size(max = 50, message = "No máximo 50 estágios de cada vez.") List<Long> estagioIds,
        @NotNull(message = "A data é obrigatória.") LocalDate data,
        @NotNull(message = "O tipo é obrigatório.") TipoDiaEspecial tipo,
        @Size(max = 500, message = "A nota não pode exceder 500 caracteres.") String nota) {

    public DiaEspecialRequest dia() {
        return new DiaEspecialRequest(data, tipo, nota);
    }
}
