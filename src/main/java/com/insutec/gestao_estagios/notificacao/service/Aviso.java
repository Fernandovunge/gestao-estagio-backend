package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;

/** Um aviso por criar: para quem, o texto já montado e se vai também por email. */
public record Aviso(Long destinatarioId, TipoNotificacao tipo, String titulo, String mensagem,
                    String link, String referencia, boolean email) {

    public static Aviso de(Long destinatarioId, TipoNotificacao tipo, String titulo, String mensagem,
                           String link, String referencia) {
        return new Aviso(destinatarioId, tipo, titulo, mensagem, link, referencia, tipo.email());
    }

    public Aviso semEmail() {
        return new Aviso(destinatarioId, tipo, titulo, mensagem, link, referencia, false);
    }
}
