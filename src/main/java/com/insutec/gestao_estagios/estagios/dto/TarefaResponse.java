package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.EstadoTarefa;

import java.time.Instant;
import java.time.LocalDate;

/** podeReabrirAte: até quando o supervisor pode reabrir; null se não pode. */
public record TarefaResponse(
        Long id,
        String titulo,
        String descricao,
        LocalDate dataPrevista,
        EstadoTarefa estado,
        Instant concluidaEm,
        Ref concluidaPor,
        Boolean noPrazo,
        int reaberturas,
        String motivoCancelamento,
        Instant podeReabrirAte) {
}
