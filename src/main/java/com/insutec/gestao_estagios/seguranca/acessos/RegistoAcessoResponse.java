package com.insutec.gestao_estagios.seguranca.acessos;

import java.time.Instant;

/** Uma linha do registo de acessos, como o ADMIN a vê. */
public record RegistoAcessoResponse(
        Long id,
        Long usuarioId,
        String nomeUsuario,
        String identificador,
        EventoAcesso evento,
        String ip,
        String userAgent,
        Instant criadoEm) {
}
