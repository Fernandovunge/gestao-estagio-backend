package com.insutec.gestao_estagios.vagas.dto;

import com.insutec.gestao_estagios.estudantes.dto.CursoResumo;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record VagaResponse(
        Long id,
        Long empresaId,
        String nomeEmpresa,
        String titulo,
        String descricao,
        String requisitos,
        String areaFormacao,
        String modalidade,
        String localizacao,
        Integer numeroVagas,
        Instant dataPublicacao,
        LocalDate dataLimiteCandidatura,
        EstadoVaga estado,
        Instant criadoEm,
        Instant atualizadoEm,
        List<VagaCompetenciaResponse> competencias,
        List<CursoResumo> cursosAlvo,
        /** Só em GET /vagas/minhas: candidaturas por etapa; null nas outras rotas. */
        ResumoCandidaturas candidaturas,
        /** O Plano Base que o candidato vê (spec 2026-11-16); null se a vaga não tiver. */
        /** Só nas rotas da empresa; omitido nas respostas públicas (o candidato não vê o plano). */
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        PlanoBaseResumo planoBase
) {
}
