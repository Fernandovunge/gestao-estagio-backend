package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.DecisaoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Uma atividade do plano; submetidaEm, decisao e comentario são da última entrega. Os campos a partir de faseId
 * são os do documento de estruturação (spec 2026-11-16); tarefasFeitas/tarefasTotal dão o progresso.
 */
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
        String motivoCancelamento,
        Long faseId,
        String codigo,
        String objetivo,
        List<String> competencias,
        String orientacoes,
        LocalDate dataInicioPrevista,
        String responsavel,
        String resultadoEsperado,
        String criterioConclusao,
        String evidencia,
        Instant iniciadaEm,
        Instant concluidaEm,
        int tarefasFeitas,
        int tarefasTotal) {
}
