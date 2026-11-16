package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.AtividadeResponse;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.SubmissaoAtividade;

final class AtividadeMapper {

    private AtividadeMapper() {
    }

    static AtividadeResponse paraResponse(Atividade a) {
        SubmissaoAtividade u = a.ultimaSubmissao();
        return new AtividadeResponse(a.getId(), a.getOrdem(), a.getTitulo(), a.getDescricao(), a.getPrazo(), a.getEstado(),
                u == null ? null : u.getSubmetidaEm(),
                u == null ? null : u.getDecisao(),
                u == null ? null : u.getComentario(),
                a.getSubmissoes().size(),
                a.getMotivoCancelamento());
    }
}
