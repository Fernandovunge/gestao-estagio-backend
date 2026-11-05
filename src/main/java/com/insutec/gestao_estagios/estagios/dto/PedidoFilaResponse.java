package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao;

import java.time.Instant;

/** Um pedido de interrupção na fila da coordenação. */
public record PedidoFilaResponse(
        Long id,
        Long estagioId,
        Ref estudante,
        String numeroEstudante,
        Ref empresa,
        OrigemEstagio origem,
        Ref pedidoPor,
        String motivo,
        Instant criadoEm) {

    public static PedidoFilaResponse de(PedidoInterrupcao p) {
        var e = p.getEstagio();
        var u = e.getEstudante().getUsuario();
        return new PedidoFilaResponse(p.getId(), e.getId(),
                new Ref(e.getEstudante().getId(), u == null ? null : u.getNomeCompleto()),
                e.getEstudante().getNumeroEstudante(),
                e.getEmpresa() == null ? null : new Ref(e.getEmpresa().getId(), e.getEmpresa().getNome()),
                p.getOrigem(), Ref.de(p.getPedidoPor()), p.getMotivo(), p.getCriadoEm());
    }
}
