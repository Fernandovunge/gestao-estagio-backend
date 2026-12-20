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

    public record Pendentes(long cartasPorValidar, long estagiosSemOrientador, long pedidosInterrupcao) {
    }

    /** estagios = a soma dos três tipos de estagiosPorTipo. */
    public record PorCurso(Long cursoId, String nome, long estudantes, long aptos, long candidaturas, long estagios,
                           EstagiosPorTipo estagiosPorTipo) {
    }

    /** Estágios numa empresa parceira, internos (no próprio INSUTEC) e externos. */
    public record EstagiosPorTipo(long empresa, long interno, long externo) {
        public static final EstagiosPorTipo NENHUM = new EstagiosPorTipo(0, 0, 0);

        public long total() {
            return empresa + interno + externo;
        }
    }
}
