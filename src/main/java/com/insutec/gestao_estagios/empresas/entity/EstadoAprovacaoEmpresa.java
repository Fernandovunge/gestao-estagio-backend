package com.insutec.gestao_estagios.empresas.entity;

public enum EstadoAprovacaoEmpresa {
    PENDENTE,
    APROVADA,
    REJEITADA,
    /** Empresa de um estágio externo: sem conta e fora da lista de parceiras. */
    EXTERNA,
    /** A empresa da própria instituição, para os estágios internos: sem conta e fora de todas as listas. */
    INTERNA
}
