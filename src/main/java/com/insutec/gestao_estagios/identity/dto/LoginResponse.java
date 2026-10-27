package com.insutec.gestao_estagios.identity.dto;

import com.insutec.gestao_estagios.identity.entity.Papel;

import java.util.Set;

public record LoginResponse(
        String token,
        String tipoToken,
        long expiracaoEmSegundos,
        boolean alteracaoSenhaObrigatoria,
        Set<String> papeis
) {
    public LoginResponse{
        papeis = papeis == null ? Set.of() : Set.copyOf(papeis);
    }
}
