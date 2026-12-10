package com.insutec.gestao_estagios.ia.compatibilidade.dto;

import java.util.List;

/** S: o cosseno entre o perfil e a vaga, passado a 0–100, e pistas (competências da vaga no texto do perfil). */
public record SemanticaResponse(
        boolean avaliada,
        Double cosseno,
        Integer valor,
        String explicacao,
        List<String> pistasTem,
        List<String> pistasFalta
) {
}
