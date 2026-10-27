package com.insutec.gestao_estagios.documentos.dto;

/** Um tipo de documento ativo e o documento do estudante (null se não enviou). */
public record DocumentoSituacaoResponse(
        Long tipoDocumentoId,
        String tipoNome,
        String descricao,
        boolean obrigatorio,
        DocumentoResponse documento
) {
}
