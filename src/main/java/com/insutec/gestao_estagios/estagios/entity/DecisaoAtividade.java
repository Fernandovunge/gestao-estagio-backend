package com.insutec.gestao_estagios.estagios.entity;

/** Decisão do supervisor sobre uma entrega. */
public enum DecisaoAtividade {
    VALIDADA,
    REJEITADA,
    /** Correções pedidas: a entrega fica como estava e o estagiário envia uma nova versão (spec 2026-11-16). */
    CORRECAO
}
