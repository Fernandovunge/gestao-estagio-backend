package com.insutec.gestao_estagios.cartas.dto;

import com.insutec.gestao_estagios.cartas.entity.EstadoCarta;
import com.insutec.gestao_estagios.cartas.entity.PedidoCarta;

import java.time.Instant;
import java.time.LocalDate;

/** Um pedido de carta; {@code orientador} nulo antes da triagem; {@code numero} e {@code validaAte} só depois de emitida. */
public record PedidoCartaResponse(Long id, String entidade, String destinatario, String nota, EstadoCarta estado, String motivo,
                                  Estudante estudante, Ref orientador, String numero, Instant criadoEm, Instant emitidaEm,
                                  LocalDate validaAte) {

    public record Estudante(Long id, String nome, String numero, String curso) {
    }

    public record Ref(Long id, String nome) {
    }

    public static PedidoCartaResponse de(PedidoCarta p) {
        var e = p.getEstudante();
        return new PedidoCartaResponse(p.getId(), p.getEntidade(), p.getDestinatario(), p.getNota(), p.getEstado(), p.getMotivo(),
                new Estudante(e.getId(), e.getUsuario().getNomeCompleto(), e.getNumeroEstudante(), e.getCurso() == null ? null : e.getCurso().getNome()),
                p.getOrientador() == null ? null : new Ref(p.getOrientador().getId(), p.getOrientador().getUsuario().getNomeCompleto()),
                p.getNumero(), p.getCriadoEm(), p.getAssinadoEm(), p.getValidaAte());
    }
}
