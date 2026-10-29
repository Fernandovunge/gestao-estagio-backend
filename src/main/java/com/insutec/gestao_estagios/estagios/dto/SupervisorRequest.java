package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotNull;

public record SupervisorRequest(@NotNull(message = "O supervisor é obrigatório.") Long supervisorId) {
}
