package com.insutec.gestao_estagios.documentos.dto;

import com.insutec.gestao_estagios.documentos.entity.OrigemDocumento;

/** Um tipo de documento ativo e o documento do estudante (null se não enviou). */
public record DocumentoSituacaoResponse(
        Long tipoDocumentoId,
        String tipoNome,
        String descricao,
        boolean obrigatorio,
        DocumentoResponse documento,
        OrigemDocumento origem,
        boolean exigeValidacao
) {
}
