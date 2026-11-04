package com.insutec.gestao_estagios.painel.dto;

import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;

import java.time.Instant;

/** Um email de aviso que falhou depois das tentativas (o aviso continua no sino do destinatário). */
public record EmailFalhadoResponse(Long id, String para, TipoNotificacao tipo, String titulo, Instant criadaEm,
                                   short tentativas) {
}
