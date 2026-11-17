package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.constraints.NotNull;

public record MarcarTarefaRequest(@NotNull(message = "Indique se a tarefa está feita.") Boolean feita) {
}
