package com.insutec.gestao_estagios.estudantes.dto;

import com.insutec.gestao_estagios.estudantes.entity.EstudanteCompetencia;

public record CompetenciaNivelResponse(Long competenciaId, String nome, int nivel) {

    public static CompetenciaNivelResponse de(EstudanteCompetencia ec) {
        return new CompetenciaNivelResponse(
                ec.getCompetencia().getId(), ec.getCompetencia().getNome(), ec.getNivel());
    }
}
