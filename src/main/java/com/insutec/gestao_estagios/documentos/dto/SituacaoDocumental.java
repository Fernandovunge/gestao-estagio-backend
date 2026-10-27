package com.insutec.gestao_estagios.documentos.dto;

import java.util.List;

/**
 * Estado dos documentos de um estudante, usado nas fases seguintes:
 * a candidatura exige podeCandidatar; o início do estágio exige
 * documentosValidados. As listas têm nomes de tipos de documento.
 */
public record SituacaoDocumental(
        boolean podeCandidatar,
        boolean documentosValidados,
        List<String> obrigatoriosEmFalta,
        List<String> pendentes,
        List<String> rejeitados
) {
}
