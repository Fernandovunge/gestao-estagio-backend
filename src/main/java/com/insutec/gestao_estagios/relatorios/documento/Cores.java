package com.insutec.gestao_estagios.relatorios.documento;

/**
 * A cor dos documentos: a mesma do sistema e do site do INSUTEC (docs/06-cores-por-papel.md, frontend).
 * Linhas e cabeçalhos das tabelas no azul profundo das secções do site; títulos no azul-noite do rodapé.
 */
public record Cores(String papel, String titulo) {

    public static final Cores INSUTEC = new Cores("#10437e", "#012758");
}
