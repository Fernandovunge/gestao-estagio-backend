package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;

/**
 * Filtros da lista de estágios. Os últimos cinco só valem para a coordenação (e o ADMIN):
 * nos outros papéis são ignorados e o âmbito fica o do papel.
 */
public record FiltroEstagios(
        EstadoEstagio estado,
        boolean atrasado,
        boolean semOrientador,
        boolean interrupcaoPedida,
        String termo,
        Long cursoId,
        Long orientadorId) {

    public static FiltroEstagios so(EstadoEstagio estado, boolean atrasado) {
        return new FiltroEstagios(estado, atrasado, false, false, null, null, null);
    }

    /** "  Ana " → "%ana%"; vazio → null. */
    public String termoPesquisa() {
        return termo == null || termo.isBlank() ? null : "%" + termo.trim().toLowerCase() + "%";
    }
}
