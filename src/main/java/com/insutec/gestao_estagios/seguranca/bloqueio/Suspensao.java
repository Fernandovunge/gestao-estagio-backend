package com.insutec.gestao_estagios.seguranca.bloqueio;

import java.time.Instant;

/** O identificador não pode tentar entrar até {@code ate}; faltam {@code segundos} (arredondados para cima). */
public record Suspensao(Instant ate, long segundos) {
}
