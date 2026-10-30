package com.insutec.gestao_estagios.documentos.entity;

public enum EstadoDocumento {
    PENDENTE, VALIDADO, REJEITADO,
    /** Documento do INSUTEC carregado pela coordenação, à espera de o estudante confirmar. */
    POR_CONFIRMAR,
    /** O estudante relatou uma inconsistência; a coordenação tem de o substituir. */
    CONTESTADO
}
