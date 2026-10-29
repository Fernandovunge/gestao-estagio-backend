package com.insutec.gestao_estagios.estagios.dto;

import java.time.Instant;

public record HistoricoTarefaResponse(String evento, Ref autor, String detalhe, Instant criadoEm) {
}
