package com.insutec.gestao_estagios.shared.exception;

/**
 * O utilizador está autenticado, mas não pode aceder a este recurso
 * (por exemplo, uma empresa a gerir a vaga de outra). Resulta em 403.
 */
public class AcessoNegadoException extends RuntimeException {
    public AcessoNegadoException(String message) {
        super(message);
    }
}
