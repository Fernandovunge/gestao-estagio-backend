package com.insutec.gestao_estagios.estagios.dto;

import java.time.Instant;
import java.time.LocalDate;

/** Uma atividade submetida na fila do supervisor (ou do orientador, nos externos). */
public record AtividadePorValidarResponse(
        Long atividadeId,
        Long estagioId,
        Ref estudante,
        String numeroEstudante,
        String titulo,
        String descricaoPlano,
        LocalDate prazo,
        Instant submetidaEm,
        int anexos) {
}
