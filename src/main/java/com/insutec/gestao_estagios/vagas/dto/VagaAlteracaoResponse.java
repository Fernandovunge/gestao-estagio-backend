package com.insutec.gestao_estagios.vagas.dto;

import com.insutec.gestao_estagios.estagios.dto.Ref;

import java.time.Instant;

public record VagaAlteracaoResponse(String campo, String antes, String depois, Ref alteradoPor, Instant alteradoEm) {
}
