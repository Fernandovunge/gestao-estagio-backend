package com.insutec.gestao_estagios.ia.cliente;

/** O serviço de IA recusou o pedido (4xx): o problema está nos dados enviados. */
public class IaPedidoRejeitadoException extends RuntimeException {
    private final int status;

    public IaPedidoRejeitadoException(int status, String detalhe) {
        super(detalhe);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }
}
