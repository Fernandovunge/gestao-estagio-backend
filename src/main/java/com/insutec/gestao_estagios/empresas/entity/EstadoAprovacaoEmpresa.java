package com.insutec.gestao_estagios.empresas.entity;

public enum EstadoAprovacaoEmpresa {
    PENDENTE,
    APROVADA,
    REJEITADA,
    /** Empresa de um estágio externo: sem conta e fora da lista de parceiras. */
    EXTERNA
}
