package com.insutec.gestao_estagios.candidaturas.dto;

import com.insutec.gestao_estagios.candidaturas.entity.FormatoEntrevista;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/** dataHora em ISO-8601 com fuso, ex.: 2026-11-05T10:00:00+01:00 */
public record EntrevistaRequest(
        @NotNull(message = "Indique a data e hora da entrevista.")
        OffsetDateTime dataHora,

        @NotNull(message = "Indique o formato da entrevista (PRESENCIAL ou ONLINE).")
        FormatoEntrevista formato,

        @Size(max = 255, message = "O local não pode exceder 255 caracteres.")
        String local,

        @Size(max = 500, message = "O link não pode exceder 500 caracteres.")
        String link,

        @Size(max = 1000, message = "As notas não podem exceder 1000 caracteres.")
        String notas
) {
}
