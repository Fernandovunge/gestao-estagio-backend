package com.insutec.gestao_estagios.documentos.dto;

import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;

import java.time.Instant;

public record DocumentoPendenteResponse(
        Long id,
        Long estudanteId,
        String nomeEstudante,
        String numeroEstudante,
        Long tipoDocumentoId,
        String tipoNome,
        Instant submetidoEm
) {
    public static DocumentoPendenteResponse de(DocumentoEstudante d) {
        return new DocumentoPendenteResponse(
                d.getId(),
                d.getEstudante().getId(),
                d.getEstudante().getUsuario().getNomeCompleto(),
                d.getEstudante().getNumeroEstudante(),
                d.getTipoDocumento().getId(),
                d.getTipoDocumento().getNome(),
                d.getSubmetidoEm());
    }
}
