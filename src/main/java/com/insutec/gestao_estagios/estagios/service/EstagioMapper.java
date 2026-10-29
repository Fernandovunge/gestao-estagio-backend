package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.HistoricoEstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.HistoricoEstagio;

import java.util.List;

/** Entidades → respostas da API. */
public final class EstagioMapper {

    private EstagioMapper() {
    }

    public static EstagioResponse paraResponse(Estagio e, List<String> pendencias, boolean atrasado,
                                               boolean pedidoAberto) {
        return new EstagioResponse(
                e.getId(),
                e.getEstado(),
                Ref.de(e.getEstudante().getUsuario()),
                e.getEstudante().getNumeroEstudante(),
                new Ref(e.getVaga().getId(), e.getVaga().getTitulo()),
                new Ref(e.getEmpresa().getId(), e.getEmpresa().getNome()),
                e.getSupervisor() == null ? null : Ref.de(e.getSupervisor().getUsuario()),
                e.getOrientador() == null ? null : Ref.de(e.getOrientador().getUsuario()),
                e.getDataInicio(),
                e.getDataFim(),
                e.getInicioEfetivo(),
                e.getHorasSemanais(),
                e.getDiasTrabalho() == null ? List.of() : List.copyOf(e.getDiasTrabalho()),
                atrasado,
                pendencias,
                pedidoAberto,
                e.getMotivoInterrupcao());
    }

    public static HistoricoEstagioResponse paraResponse(HistoricoEstagio h) {
        return new HistoricoEstagioResponse(h.getEvento(), h.getOrigem(), Ref.de(h.getAutor()),
                h.getDetalhe(), h.getCriadoEm());
    }
}
