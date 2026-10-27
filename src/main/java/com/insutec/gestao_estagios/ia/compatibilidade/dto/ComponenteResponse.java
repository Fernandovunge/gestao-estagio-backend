package com.insutec.gestao_estagios.ia.compatibilidade.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Uma parte da compatibilidade. Não avaliada = sem dados; o peso passa para as outras. */
public record ComponenteResponse(
        ChaveComponente chave,
        String nome,
        int peso,
        boolean avaliado,
        Integer percentagem,
        String explicacao,
        @JsonInclude(JsonInclude.Include.NON_NULL) DetalheCompetencias detalhe
) {
}
