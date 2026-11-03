package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.dto.NotificacaoResponse;
import org.springframework.stereotype.Component;

/** Entrega os avisos em tempo real (SSE). */
@Component
public class CanalTempoReal {

    public void enviar(Long usuarioId, NotificacaoResponse aviso) {
    }
}
