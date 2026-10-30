package com.insutec.gestao_estagios.documentos.dto;

import com.insutec.gestao_estagios.documentos.entity.DocumentoOcorrencia;
import com.insutec.gestao_estagios.documentos.entity.TipoOcorrencia;

import java.time.Instant;

public record OcorrenciaResponse(TipoOcorrencia tipo, String mensagem, String autor, Instant ocorridoEm) {
    public static OcorrenciaResponse de(DocumentoOcorrencia o) {
        return new OcorrenciaResponse(o.getTipo(), o.getMensagem(),
                o.getAutor() == null ? null : o.getAutor().getNomeCompleto(), o.getOcorridoEm());
    }
}
