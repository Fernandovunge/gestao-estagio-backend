package com.insutec.gestao_estagios.identity.dto;

import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.entity.Usuario;

import java.time.Instant;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Dados de uma conta para a administração (nunca inclui a senha). */
public record ContaResumoResponse(
        Long id,
        String nomeCompleto,
        String email,
        Set<String> papeis,
        boolean contaAtiva,
        boolean alteracaoSenhaObrigatoria,
        Instant criadoEm
) {
    public static ContaResumoResponse de(Usuario u) {
        return new ContaResumoResponse(
                u.getId(), u.getNomeCompleto(), u.getEmail(),
                u.getPapeis().stream().map(Papel::getNome).collect(Collectors.toCollection(TreeSet::new)),
                Boolean.TRUE.equals(u.getContaAtiva()),
                Boolean.TRUE.equals(u.getAlteracaoSenhaObrigatoria()),
                u.getCriadoEm());
    }
}
