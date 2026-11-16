package com.insutec.gestao_estagios.estagios.eventos;

/** Foi dado um novo prazo a uma atividade não entregue ou rejeitada. */
public record AtividadeNovoPrazo(Long atividadeId, Long autorId) {
}
