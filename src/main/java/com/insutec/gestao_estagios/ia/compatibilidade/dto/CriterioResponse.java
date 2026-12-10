package com.insutec.gestao_estagios.ia.compatibilidade.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Um critério de P. pesoEfetivo = peso depois de repartir os dos critérios não avaliados (soma 100);
 * pontos = pesoEfetivo × valor / 100.
 */
public record CriterioResponse(
        CodigoCriterio codigo,
        String nome,
        int peso,
        double pesoEfetivo,
        boolean avaliado,
        Integer valor,
        Double pontos,
        String explicacao,
        @JsonInclude(JsonInclude.Include.NON_NULL) DetalheCompetencias detalhe
) {
}
