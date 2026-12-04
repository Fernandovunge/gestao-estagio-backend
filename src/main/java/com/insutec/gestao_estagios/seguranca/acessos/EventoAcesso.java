package com.insutec.gestao_estagios.seguranca.acessos;

/** O que aconteceu num acesso (ver docs/api/seguranca.md). */
public enum EventoAcesso {
    LOGIN_SUCESSO,
    LOGIN_SENHA_ERRADA,
    LOGIN_IDENTIFICADOR_DESCONHECIDO,
    LOGIN_CONTA_INDISPONIVEL,
    LOGIN_BLOQUEADO,
    BLOQUEIO_ATIVADO,
    LIMITE_IP,
    SENHA_ALTERADA,
    SENHA_ALTERACAO_FALHADA,
    SENHA_REPOSTA,
    /** Relatórios (spec 2026-12-04): quem emitiu um relatório; identificador = tipo e período. */
    RELATORIO_EMITIDO
}
