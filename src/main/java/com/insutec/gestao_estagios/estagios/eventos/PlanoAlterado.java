package com.insutec.gestao_estagios.estagios.eventos;

/** O plano de atividades de um estágio foi aplicado ou gravado com mudanças. */
public record PlanoAlterado(Long estagioId, Long autorId) {
}
