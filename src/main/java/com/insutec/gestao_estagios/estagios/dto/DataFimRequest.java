package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record DataFimRequest(@NotNull(message = "A data de fim é obrigatória.") LocalDate dataFim) {
}
