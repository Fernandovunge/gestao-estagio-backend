package com.insutec.gestao_estagios.notificacao.dto;

import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;

import java.time.Instant;

public record NotificacaoResponse(Long id, TipoNotificacao tipo, String titulo, String mensagem, String link,
                                  boolean lida, Instant criadaEm) {

    public static NotificacaoResponse de(Notificacao n) {
        return new NotificacaoResponse(n.getId(), n.getTipo(), n.getTitulo(), n.getMensagem(), n.getLink(),
                n.getLidaEm() != null, n.getCriadaEm());
    }
}
