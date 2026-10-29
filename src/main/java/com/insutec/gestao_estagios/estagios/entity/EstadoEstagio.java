package com.insutec.gestao_estagios.estagios.entity;

/** Ciclo de vida do estágio (spec da Fase 4, §1). */
public enum EstadoEstagio {
    EM_PREPARACAO, EM_CURSO, CONCLUIDO, INTERROMPIDO;

    /** CONCLUIDO e INTERROMPIDO não mudam mais. */
    public boolean finalizado() {
        return this == CONCLUIDO || this == INTERROMPIDO;
    }
}
