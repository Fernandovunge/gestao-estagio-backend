package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;

import java.time.LocalDate;

/**
 * Filtros da lista de estágios. Do semOrientador em diante só valem para a coordenação (e o ADMIN):
 * nos outros papéis são ignorados e o âmbito fica o do papel. tipo, semInterrompidos, de e ate são os
 * que o número "Estágios" do painel da coordenação abre (de e ate: dias de Luanda, os dois incluídos).
 */
public record FiltroEstagios(
        EstadoEstagio estado,
        boolean atrasado,
        boolean semOrientador,
        boolean interrupcaoPedida,
        String termo,
        Long cursoId,
        Long orientadorId,
        TipoEstagio tipo,
        boolean semInterrompidos,
        LocalDate de,
        LocalDate ate,
        /** Painel E4: os estágios de uma empresa (só para a gestão). */
        Long empresaId,
        /** Painel E4: só em preparação ou em curso. */
        boolean aDecorrer) {

    public enum TipoEstagio { EMPRESA, INTERNO, EXTERNO }

    /** Os filtros de sempre, sem os do painel. */
    public FiltroEstagios(EstadoEstagio estado, boolean atrasado, boolean semOrientador, boolean interrupcaoPedida,
                          String termo, Long cursoId, Long orientadorId) {
        this(estado, atrasado, semOrientador, interrupcaoPedida, termo, cursoId, orientadorId, null, false, null, null);
    }

    /** Os filtros do painel antigo, sem empresa nem "a decorrer". */
    public FiltroEstagios(EstadoEstagio estado, boolean atrasado, boolean semOrientador, boolean interrupcaoPedida,
                          String termo, Long cursoId, Long orientadorId, TipoEstagio tipo, boolean semInterrompidos,
                          LocalDate de, LocalDate ate) {
        this(estado, atrasado, semOrientador, interrupcaoPedida, termo, cursoId, orientadorId, tipo, semInterrompidos,
                de, ate, null, false);
    }

    /** "  Ana " → "%ana%"; vazio → null. */
    public String termoPesquisa() {
        return termo == null || termo.isBlank() ? null : "%" + termo.trim().toLowerCase() + "%";
    }
}
