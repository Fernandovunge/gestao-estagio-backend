package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.estagios.dto.Ref;

import java.time.Instant;

public record HistoricoAvaliacaoResponse(String evento, Ref autor, String detalhe, Instant criadoEm) {
}
