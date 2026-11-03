package com.insutec.gestao_estagios.externos.eventos;

/** Um pedido de estágio externo foi criado, aprovado ou rejeitado (o ouvinte lê o estado). */
public record PedidoExternoMudou(Long pedidoId, Long autorId) {
}
