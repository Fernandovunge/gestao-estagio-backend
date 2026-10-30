package com.insutec.gestao_estagios.documentos.dto;

import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemValidacao;
import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;

import java.time.Instant;

public record DocumentoResponse(
        Long id,
        Long tipoDocumentoId,
        String tipoNome,
        EstadoDocumento estado,
        String motivoRejeicao,
        Instant submetidoEm,
        Instant validadoEm,
        FicheiroResponse ficheiro,
        OrigemValidacao origemValidacao,
        // Inconsistência relatada pelo estudante (documentos do INSUTEC).
        String mensagemEstudante
) {
    public static DocumentoResponse de(DocumentoEstudante doc) {
        return doc == null ? null : new DocumentoResponse(
                doc.getId(),
                doc.getTipoDocumento().getId(),
                doc.getTipoDocumento().getNome(),
                doc.getEstado(),
                doc.getMotivoRejeicao(),
                doc.getSubmetidoEm(),
                doc.getValidadoEm(),
                FicheiroResponse.de(doc.getFicheiro()),
                doc.getOrigemValidacao(),
                doc.getMensagemEstudante());
    }
}
