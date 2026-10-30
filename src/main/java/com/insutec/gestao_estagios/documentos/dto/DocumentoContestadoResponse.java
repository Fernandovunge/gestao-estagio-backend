package com.insutec.gestao_estagios.documentos.dto;

import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;

import java.time.Instant;

/** Documento do INSUTEC em que o estudante relatou uma inconsistência. */
public record DocumentoContestadoResponse(Long id, Long estudanteId, String nomeEstudante, String numeroEstudante,
                                          Long tipoDocumentoId, String tipoNome, String mensagem, Instant contestadoEm,
                                          Long ficheiroId) {
    public static DocumentoContestadoResponse de(DocumentoEstudante d) {
        return new DocumentoContestadoResponse(d.getId(), d.getEstudante().getId(),
                d.getEstudante().getUsuario().getNomeCompleto(), d.getEstudante().getNumeroEstudante(),
                d.getTipoDocumento().getId(), d.getTipoDocumento().getNome(), d.getMensagemEstudante(),
                d.getContestadoEm(), d.getFicheiro().getId());
    }
}
