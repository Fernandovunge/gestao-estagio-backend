package com.insutec.gestao_estagios.documentos.eventos;

/** Um tipo de documento passou a ser pedido a todos: criado obrigatório, mudado para obrigatório ou reativado. */
public record DocumentoObrigatorioPedido(Long tipoId, Long autorId) {
}
