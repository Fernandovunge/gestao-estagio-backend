package com.insutec.gestao_estagios.vagas.dto;

public record VagaCompetenciaResponse(Long competenciaId, String nome, boolean obrigatoria, int nivelMinimo) {
}
