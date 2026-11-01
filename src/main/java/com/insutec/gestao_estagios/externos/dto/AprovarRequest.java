package com.insutec.gestao_estagios.externos.dto;

import jakarta.validation.constraints.NotNull;

public record AprovarRequest(@NotNull(message = "Escolha o orientador.") Long orientadorId) {
}
