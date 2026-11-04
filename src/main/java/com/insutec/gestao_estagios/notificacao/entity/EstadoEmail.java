package com.insutec.gestao_estagios.notificacao.entity;

/** Estado do email de um aviso: só os avisos importantes de contas ativas ficam PENDENTE. */
public enum EstadoEmail {
    NAO_APLICAVEL, PENDENTE, ENVIADO, FALHOU
}
