package com.insutec.gestao_estagios.externos.dto;

import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;

/** Pedido visto pela coordenação: com o estudante e o aviso de NIF já registado. */
public record PedidoExternoCoordResponse(
        PedidoExternoResponse pedido,
        Long estudanteId,
        String estudanteNome,
        String numeroEstudante,
        String cursoNome,
        /** "Esta empresa já está registada no sistema (Nome)." ou null. */
        String avisoNif) {

    public static PedidoExternoCoordResponse de(PedidoEstagioExterno p, String avisoNif) {
        var e = p.getEstudante();
        return new PedidoExternoCoordResponse(PedidoExternoResponse.de(p), e.getId(), e.getUsuario().getNomeCompleto(),
                e.getNumeroEstudante(), e.getCurso() == null ? null : e.getCurso().getNome(), avisoNif);
    }
}
