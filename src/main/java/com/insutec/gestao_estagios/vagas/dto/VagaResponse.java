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
        /** O Plano Base da vaga, só nas rotas da empresa; omitido nas respostas públicas (o candidato não o vê). */
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        PlanoBaseResumo planoBase,
        /** O website da empresa, quando existe (spec 2026-11-21). */
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        String websiteEmpresa,
        /** Requisitos obrigatórios (spec 2026-12-10): quem não os cumpre não se pode candidatar. */
        boolean soCursosIndicados,
        Short anoMinimo,
        boolean modalidadeExigida
) {
}
