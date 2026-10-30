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
        List<String> rejeitados,
        // Obrigatórios do INSUTEC que o estudante ainda não confirmou (ou contestou).
        List<String> porConfirmar
) {
    public SituacaoDocumental(boolean podeCandidatar, boolean documentosValidados, List<String> obrigatoriosEmFalta,
                              List<String> pendentes, List<String> rejeitados) {
        this(podeCandidatar, documentosValidados, obrigatoriosEmFalta, pendentes, rejeitados, List.of());
    }
}
