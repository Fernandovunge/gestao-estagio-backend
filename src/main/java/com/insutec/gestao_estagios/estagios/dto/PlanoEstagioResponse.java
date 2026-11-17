package com.insutec.gestao_estagios.estagios.dto;

import java.time.Instant;
import java.util.List;

/** Cabeçalho do plano de um estágio e o histórico das alterações ao plano (spec 2026-11-16 §4 e §7). */
public record PlanoEstagioResponse(
        String departamento,
        String regime,
        String objetivoGeral,
        List<String> objetivosEspecificos,
        List<String> competencias,
        List<Fase> fases,
        Instant formalizadoEm,
        Long modeloOrigemId,
        List<Historico> historico) {

    public record Fase(Long id, int ordem, String nome, String finalidade) {
    }

    public record Historico(String evento, Ref autor, String detalhe, Instant criadoEm) {
    }
}
