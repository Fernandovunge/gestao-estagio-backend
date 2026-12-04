package com.insutec.gestao_estagios.notificacao.service;

import java.util.List;

/** Um email pronto a enviar: versão em texto e em HTML, e os anexos (gerados no momento do envio). */
public record Email(String para, String assunto, String texto, String html, List<Anexo> anexos) {

    public Email {
        anexos = anexos == null ? List.of() : List.copyOf(anexos);
    }

    public Email(String para, String assunto, String texto, String html) {
        this(para, assunto, texto, html, List.of());
    }

    /** Um ficheiro anexo: nome, tipo (ex.: application/pdf) e conteúdo. */
    public record Anexo(String nome, String tipo, byte[] conteudo) {
    }
}
