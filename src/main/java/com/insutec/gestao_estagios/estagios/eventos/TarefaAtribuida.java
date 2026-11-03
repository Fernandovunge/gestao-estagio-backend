package com.insutec.gestao_estagios.estagios.eventos;

/** Tarefa criada ou reaberta para o estudante. */
public record TarefaAtribuida(Long tarefaId, boolean reaberta, Long autorId) {
}
