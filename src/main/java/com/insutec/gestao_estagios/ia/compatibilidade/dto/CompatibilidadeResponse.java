package com.insutec.gestao_estagios.ia.compatibilidade.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.Instant;
import java.util.List;

/**
 * Compatibilidade estudante↔vaga segundo a monografia (2.5): elegibilidade, P, S e Score (0–100), explicada.
 * Quem não é elegível tem compatibilidade, fórmula e valorExato a null.
 *
 * @param valorExato Score antes de arredondar (é o que se grava na candidatura)
 */
public record CompatibilidadeResponse(
        EstadoCompatibilidade estado,
        Integer compatibilidade,
        boolean elegivel,
        List<String> motivos,
        Formula formula,
        List<CriterioResponse> criterios,
        SemanticaResponse semantica,
        List<Sugestao> sugestoes,
        Instant calculadoEm,
        @JsonIgnore Double valorExato
) {
    public static CompatibilidadeResponse aCalcular() {
        return new CompatibilidadeResponse(EstadoCompatibilidade.A_CALCULAR, null, true, List.of(), null, List.of(),
                null, List.of(), null, null);
    }
}
