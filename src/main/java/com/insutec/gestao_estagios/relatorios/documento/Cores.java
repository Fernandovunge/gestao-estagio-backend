package com.insutec.gestao_estagios.relatorios.documento;

/** A cor de cada papel nos documentos: os tons do INSUTEC, iguais aos do sistema (docs/06-cores-por-papel.md). */
public record Cores(String papel, String titulo) {

    public static final Cores EMPRESA = new Cores("#0e5a78", "#0a3f55");
    public static final Cores COORDENACAO = new Cores("#103e7e", "#0b2a57");
}
