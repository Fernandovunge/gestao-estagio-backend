package com.insutec.gestao_estagios.estagios.dto;

import java.time.Instant;

public record ObservacaoResponse(
        Long id,
        Ref autor,
        Long registoId,
        String texto,
        Instant criadoEm,
        Instant editadoEm,
        Instant podeAlterarAte) {
}
