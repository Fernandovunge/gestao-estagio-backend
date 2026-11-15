package com.insutec.gestao_estagios.estagios.eventos;

/** O estagiário submeteu uma atividade do plano. */
public record AtividadeSubmetida(Long atividadeId, Long autorId) {
}
