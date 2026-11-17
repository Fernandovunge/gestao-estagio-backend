package com.insutec.gestao_estagios.estagios.dto;

import java.util.List;

/** Uma atividade com todas as entregas (a mais antiga primeiro) e o histórico. */
public record AtividadeDetalheResponse(
        AtividadeResponse atividade,
        Ref estudante,
        List<SubmissaoResponse> submissoes,
        List<HistoricoAtividadeResponse> historico,
        /** Os passos da atividade, pela ordem (spec 2026-11-16 §5). */
        List<TarefaResponse> tarefas) {
}
