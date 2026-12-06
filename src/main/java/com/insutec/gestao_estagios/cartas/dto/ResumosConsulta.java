package com.insutec.gestao_estagios.cartas.dto;

import java.time.Instant;
import java.time.LocalDate;

/** Resumos só de leitura que a ficha do estudante mostra ao coordenador de curso. */
public final class ResumosConsulta {

    private ResumosConsulta() {
    }

    /** Um estágio do estudante; {@code id} abre a página do estágio. */
    public record EstagioResumo(Long id, String estado, String entidade, LocalDate dataInicio, LocalDate dataFim) {
    }

    public record CandidaturaResumo(Long id, String vaga, String entidade, String estado, Instant submetidaEm) {
    }
}
