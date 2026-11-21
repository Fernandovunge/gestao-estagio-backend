package com.insutec.gestao_estagios.identity.dto;

import java.time.Instant;

public record EmailPendenteResponse(String emailNovo, Instant pedidoEm, String pedidoPor, Instant expiraEm) {
}
