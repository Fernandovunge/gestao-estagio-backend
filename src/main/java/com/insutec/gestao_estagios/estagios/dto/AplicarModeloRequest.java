package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotNull;

public record AplicarModeloRequest(@NotNull(message = "Escolha o modelo.") Long modeloId) {
}
