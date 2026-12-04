package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;

/**
 * Um email próprio para um tipo de aviso, montado no momento do envio (ex.: o relatório semanal com o PDF anexo).
 * A fila usa-o em vez do email simples do aviso; uma exceção ao montar conta como tentativa falhada.
 */
public interface EmailEspecial {

    boolean trata(TipoNotificacao tipo);

    Email montar(Notificacao n);
}
