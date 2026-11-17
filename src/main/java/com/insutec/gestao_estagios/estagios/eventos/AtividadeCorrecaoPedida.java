package com.insutec.gestao_estagios.estagios.eventos;

/** O supervisor pediu correções a uma entrega (aviso ATIVIDADE_CORRECAO ao estagiário). */
public record AtividadeCorrecaoPedida(Long atividadeId, Long autorId) {
}
