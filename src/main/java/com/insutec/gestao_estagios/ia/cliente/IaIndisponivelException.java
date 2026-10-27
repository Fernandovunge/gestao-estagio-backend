package com.insutec.gestao_estagios.ia.cliente;

/** O serviço de IA não respondeu (ligação recusada, tempo esgotado ou erro 5xx). Não é culpa dos dados. */
public class IaIndisponivelException extends RuntimeException {
    public IaIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
