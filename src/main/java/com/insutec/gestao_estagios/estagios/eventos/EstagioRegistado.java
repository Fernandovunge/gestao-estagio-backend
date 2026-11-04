package com.insutec.gestao_estagios.estagios.eventos;

import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;

/** Uma linha nova no histórico do estágio. autorId null = sistema. */
public record EstagioRegistado(Long estagioId, EventoEstagio evento, Long autorId, String detalhe) {
}
