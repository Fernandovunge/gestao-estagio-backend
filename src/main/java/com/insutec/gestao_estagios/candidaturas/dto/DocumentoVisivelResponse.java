package com.insutec.gestao_estagios.candidaturas.dto;

import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;

import java.time.Instant;

/** Documento do candidato que a empresa pode ver (estado: PENDENTE ou VALIDADO). */
public record DocumentoVisivelResponse(Long documentoId, String tipoNome, EstadoDocumento estado,
                                       Instant submetidoEm) {
}
