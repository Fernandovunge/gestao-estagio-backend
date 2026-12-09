package com.insutec.gestao_estagios.candidaturas.dto;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.FormatoEntrevista;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * observacoesInternas vem sempre a null para o estudante. estagioInterrompido, motivoInterrupcao e interrompidoEm só
 * se preenchem para o estudante: a candidatura do estágio interrompido fica CONFIRMADA no histórico (2026-11-25).
 * elegivel: cumpre os requisitos obrigatórios da vaga (null = ainda não recalculado).
 */
public record CandidaturaResponse(
        Long id,
        VagaResumo vaga,
        EstudanteResumo estudante,
        EstadoCandidatura estado,
        String mensagem,
        Instant submetidaEm,
        Instant atualizadaEm,
        Instant prazoResposta,
        EntrevistaResponse entrevista,
        String observacoesInternas,
        BigDecimal compatibilidade,
        Boolean elegivel,
        boolean estagioInterrompido,
        String motivoInterrupcao,
        LocalDate interrompidoEm
) {
    public record VagaResumo(Long id, String titulo, Long empresaId, String nomeEmpresa) {
    }

    public record EstudanteResumo(Long id, String nomeCompleto, String numeroEstudante, String cursoNome) {
    }

    public record EntrevistaResponse(Instant dataHora, FormatoEntrevista formato, String local,
                                     String link, String notas) {
    }
}
