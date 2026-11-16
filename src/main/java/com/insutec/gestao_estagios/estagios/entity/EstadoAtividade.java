package com.insutec.gestao_estagios.estagios.entity;

/** Estados de uma atividade do plano (spec 2026-11-15). */
public enum EstadoAtividade {
    POR_SUBMETER,
    /** O estagiário começou (marcou uma tarefa ou carregou em "Começar") — spec 2026-11-16. */
    EM_EXECUCAO,
    SUBMETIDA,
    /** O supervisor pediu correções; o estagiário envia uma nova versão. */
    EM_CORRECAO,
    VALIDADA,
    REJEITADA,
    NAO_ENTREGUE,
    CANCELADA;

    /** Ainda não entregues: podem ser alteradas no plano, recebem entrega e contam para os prazos. */
    public static final java.util.Set<EstadoAtividade> ABERTOS =
            java.util.Collections.unmodifiableSet(java.util.EnumSet.of(POR_SUBMETER, EM_EXECUCAO, EM_CORRECAO));
}
