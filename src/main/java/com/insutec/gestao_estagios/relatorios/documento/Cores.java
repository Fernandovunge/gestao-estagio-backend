package com.insutec.gestao_estagios.relatorios.documento;

/** A cor de cada papel nos documentos (spec 2026-12-04, secção 3). */
public record Cores(String papel, String titulo) {

    public static final Cores EMPRESA = new Cores("#173f46", "#0c262a");
    public static final Cores COORDENACAO = new Cores("#1d4ed8", "#14305f");
}
