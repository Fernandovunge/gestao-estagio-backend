package com.insutec.gestao_estagios.notificacao.service;

/** Um email pronto a enviar: versão em texto e em HTML. */
public record Email(String para, String assunto, String texto, String html) {
}
