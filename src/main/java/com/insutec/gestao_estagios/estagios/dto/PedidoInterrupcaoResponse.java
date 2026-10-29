package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao;

import java.time.Instant;

public record PedidoInterrupcaoResponse(
        Long id,
        Long estagioId,
        OrigemEstagio origem,
        Ref pedidoPor,
        String motivo,
        EstadoPedido estado,
        String resposta,
        Ref respondidoPor,
        Instant respondidoEm,
        Instant criadoEm) {

    public static PedidoInterrupcaoResponse de(PedidoInterrupcao p) {
        return new PedidoInterrupcaoResponse(p.getId(), p.getEstagio().getId(), p.getOrigem(), Ref.de(p.getPedidoPor()),
                p.getMotivo(), p.getEstado(), p.getResposta(), Ref.de(p.getRespondidoPor()), p.getRespondidoEm(),
                p.getCriadoEm());
    }
}
