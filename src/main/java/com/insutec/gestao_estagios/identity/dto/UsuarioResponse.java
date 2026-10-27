package com.insutec.gestao_estagios.identity.dto;

import com.insutec.gestao_estagios.identity.entity.Papel;

import java.time.Instant;
import java.util.Set;

public record UsuarioResponse(
        Long id,
        String nomeCompleto,
        String email,
        Boolean contaAtiva,
        Instant criadoEm,
     Set<String> papeis
) {
    public  UsuarioResponse{
        papeis = papeis == null ? Set.of() : Set.copyOf(papeis);
    }
}
