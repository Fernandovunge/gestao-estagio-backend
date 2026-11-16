package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.DecisaoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;

import java.time.Instant;
import java.time.LocalDate;

/** Uma atividade do plano; submetidaEm, decisao e comentario são da última entrega. */
public record AtividadeResponse(
        Long id,
        int ordem,
        String titulo,
        String descricao,
        LocalDate prazo,
        EstadoAtividade estado,
        Instant submetidaEm,
        DecisaoAtividade decisao,
        String comentario,
        int submissoes,
        String motivoCancelamento) {
}
