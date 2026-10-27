package com.insutec.gestao_estagios.ia.compatibilidade.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.Instant;
import java.util.List;

/**
 * Compatibilidade estudante↔vaga (0–100), explicada por componentes.
 *
 * @param valorExato total antes de arredondar (é o que se grava na candidatura)
 */
public record CompatibilidadeResponse(
        EstadoCompatibilidade estado,
        Integer compatibilidade,
        List<ComponenteResponse> componentes,
        Instant calculadoEm,
        @JsonIgnore Double valorExato
) {
    public static CompatibilidadeResponse aCalcular() {
        return new CompatibilidadeResponse(EstadoCompatibilidade.A_CALCULAR, null, List.of(), null, null);
    }
}
