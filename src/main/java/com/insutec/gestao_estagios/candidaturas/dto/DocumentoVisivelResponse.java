package com.insutec.gestao_estagios.candidaturas.dto;

import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemDocumento;

import java.time.Instant;

/** Documento do candidato que a empresa pode ver (estado: PENDENTE ou VALIDADO). */
/** origem INSTITUICAO = emitido pelo INSUTEC (carregado pela coordenação e confirmado pelo estudante). */
public record DocumentoVisivelResponse(Long documentoId, String tipoNome, EstadoDocumento estado,
                                       Instant submetidoEm, OrigemDocumento origem) {
}
