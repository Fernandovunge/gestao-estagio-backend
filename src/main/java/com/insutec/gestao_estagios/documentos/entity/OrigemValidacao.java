package com.insutec.gestao_estagios.documentos.entity;

public enum OrigemValidacao {
    MANUAL, AUTOMATICA,
    /** Tipo que não exige validação: conta como validado ao ser enviado. */
    DISPENSADA,
    /** Documento do INSUTEC confirmado pelo próprio estudante. */
    ESTUDANTE
}
