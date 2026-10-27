package com.insutec.gestao_estagios.candidaturas.dto;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.OrigemTransicao;

import java.time.Instant;

public record HistoricoResponse(
        EstadoCandidatura estadoAnterior,
        EstadoCandidatura estadoNovo,
        OrigemTransicao origem,
        String observacao,
        Instant ocorridoEm
) {
}
