package com.insutec.gestao_estagios.avaliacao.eventos;

/** Uma linha nova no histórico da avaliação (ou um comentário no relatório intercalar). */
public record AvaliacaoRegistada(Long avaliacaoId, String evento, Long autorId, String detalhe) {
}
