package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Validar de uma vez registos de vários estágios (fila "Por validar"). */
public record LoteRegistosRequest(
        @NotEmpty(message = "Indique os registos a validar.")
        @Size(max = 100, message = "No máximo 100 registos de cada vez.") List<Long> registoIds) {
}
