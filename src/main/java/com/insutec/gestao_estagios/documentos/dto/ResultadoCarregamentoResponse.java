package com.insutec.gestao_estagios.documentos.dto;

import java.util.List;

/**
 * Resultado de um carregamento em lote (simulado ou gravado).
 * associados: ficheiro com o nº de um estudante da instituição; substitui = já tinha documento deste tipo.
 */
public record ResultadoCarregamentoResponse(
        List<Associado> associados,
        List<String> semEstudante,
        List<String> repetidos,
        List<Invalido> invalidos
) {
    public record Associado(String ficheiro, Long estudanteId, String nome, String numero, boolean substitui) {
    }

    public record Invalido(String ficheiro, String motivo) {
    }
}
