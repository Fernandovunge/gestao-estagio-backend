package com.insutec.gestao_estagios.candidaturas.eventos;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;

/** Uma candidatura mudou de estado (ou a entrevista foi reagendada). autorId null = sistema. */
public record CandidaturaMudou(Long candidaturaId, EstadoCandidatura estado, Long autorId) {
}
