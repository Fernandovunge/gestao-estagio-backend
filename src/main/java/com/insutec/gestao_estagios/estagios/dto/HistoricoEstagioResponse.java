package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;

import java.time.Instant;

public record HistoricoEstagioResponse(
        EventoEstagio evento,
        OrigemEstagio origem,
        Ref autor,
        String detalhe,
        Instant criadoEm) {
}
