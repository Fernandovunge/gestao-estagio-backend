package com.insutec.gestao_estagios.estagios.dto;

import java.time.Instant;

public record TarefaResponse(Long id, int ordem, String titulo, boolean feita, Instant feitaEm) {
}
