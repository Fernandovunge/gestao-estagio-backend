package com.insutec.gestao_estagios.painel.dto;

import com.insutec.gestao_estagios.anoletivo.dto.AnoLetivoResponse;

import java.util.List;

/** Todos os números do painel da coordenação. anoLetivo é null se não houver um ativo. */
public record PainelCoordenacaoResponse(
        AnoLetivoResponse anoLetivo,
        Totais totais,
        Candidaturas candidaturas,
        Pendentes pendentes,
        List<PorCurso> porCurso
) {
    public record Totais(long cursosAtivos, long empresas, long empresasAprovadas) {
    }

    public record Candidaturas(long porAnalisar, long emEntrevista, long comOferta, long confirmadas) {
    }

    public record Pendentes(long inconsistencias, long declaracoesPorCarregar, long cartasPorValidar,
                            long estagiosSemOrientador) {
    }

    public record PorCurso(Long cursoId, String nome, long estudantes, long aptos, long candidaturas, long estagios) {
    }
}
