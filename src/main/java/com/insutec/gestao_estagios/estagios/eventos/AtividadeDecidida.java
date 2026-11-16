package com.insutec.gestao_estagios.estagios.eventos;

/** O supervisor (ou o orientador num externo) validou ou rejeitou uma atividade. */
public record AtividadeDecidida(Long atividadeId, Long autorId) {
}
