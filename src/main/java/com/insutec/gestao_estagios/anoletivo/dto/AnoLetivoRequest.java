package com.insutec.gestao_estagios.anoletivo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDate;
import java.util.List;

public record AnoLetivoRequest(
        @NotBlank(message = "Indique o ano letivo.")
        @Pattern(regexp = "\\d{4}/\\d{4}", message = "Escreva o ano letivo como 2026/2027.")
        String designacao,
        @NotNull(message = "Indique a data de início do ano letivo.") LocalDate inicio,
        @NotNull(message = "Indique a data de fim do ano letivo.") LocalDate fim,
        @NotNull(message = "Indique as etapas do ano letivo.") List<@Valid EtapaRequest> etapas,
        /** Opcional: percentagem de estudantes com estágio a atingir (1–100). */
        Integer metaColocacao,
        /** Opcional: até quando; vazio = o fim da etapa de candidaturas. */
        LocalDate metaColocacaoData,
        /** Opcional: até quando as notas finais do ano têm de estar fechadas. */
        LocalDate notasFechadasAte
) {
}
