package com.insutec.gestao_estagios.documentos.dto;

import com.insutec.gestao_estagios.documentos.entity.AplicaA;
import com.insutec.gestao_estagios.documentos.entity.OrigemDocumento;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;

public record TipoDocumentoResponse(
        Long id,
        String nome,
        String descricao,
        boolean obrigatorio,
        boolean permiteValidacaoAutomatica,
        boolean visivelParaEmpresa,
        boolean ativo,
        OrigemDocumento origem,
        boolean exigeValidacao,
        AplicaA aplicaA
) {
    public static TipoDocumentoResponse de(TipoDocumento tipo) {
        return new TipoDocumentoResponse(
                tipo.getId(), tipo.getNome(), tipo.getDescricao(),
                Boolean.TRUE.equals(tipo.getObrigatorio()),
                Boolean.TRUE.equals(tipo.getPermiteValidacaoAutomatica()),
                Boolean.TRUE.equals(tipo.getVisivelParaEmpresa()),
                Boolean.TRUE.equals(tipo.getAtivo()),
                tipo.getOrigem(),
                Boolean.TRUE.equals(tipo.getExigeValidacao()),
                tipo.getAplicaA());
    }
}
