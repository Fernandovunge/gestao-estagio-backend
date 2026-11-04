package com.insutec.gestao_estagios.seguranca.bloqueio;

import java.time.Instant;

/** Um bloqueio por falhas de login em curso. usuarioId/nomeUsuario nulos = identificador sem conta. */
public record BloqueioAtivo(String identificador, Long usuarioId, String nomeUsuario, int falhas,
                            Instant bloqueadoAte, String ultimoIp, String navegador) {
}
