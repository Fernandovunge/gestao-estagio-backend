package com.insutec.gestao_estagios.documentos.entity;

/** Quem fornece o ficheiro de um tipo de documento. */
public enum OrigemDocumento {
    /** O estudante envia (ex.: bilhete de identidade, carta de recomendação). */
    ESTUDANTE,
    /** Emitido pelo INSUTEC: a coordenação carrega e o estudante confirma. */
    INSTITUICAO
}
