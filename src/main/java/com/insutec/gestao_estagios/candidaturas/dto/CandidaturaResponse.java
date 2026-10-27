package com.insutec.gestao_estagios.candidaturas.dto;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.FormatoEntrevista;

import java.math.BigDecimal;
import java.time.Instant;

/** observacoesInternas vem sempre a null para o estudante. */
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
        BigDecimal compatibilidade
) {
    public record VagaResumo(Long id, String titulo, Long empresaId, String nomeEmpresa) {
    }

    public record EstudanteResumo(Long id, String nomeCompleto, String numeroEstudante, String cursoNome) {
    }

    public record EntrevistaResponse(Instant dataHora, FormatoEntrevista formato, String local,
                                     String link, String notas) {
    }
}
