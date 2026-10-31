package com.insutec.gestao_estagios.estagios.entity;

/** Estado de um registo diário. */
public enum EstadoRegisto {
    /** Entrada marcada, saída ainda não (Fase 5). */
    ABERTO,
    SUBMETIDO, VALIDADO, DEVOLVIDO,
    /** Marcado pelo supervisor: o estudante não esteve; definitivo (Fase 5). */
    FALTA
}
