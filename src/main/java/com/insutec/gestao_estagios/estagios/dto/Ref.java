package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.identity.entity.Usuario;

/** Referência curta a uma pessoa ou entidade: id e nome. */
public record Ref(Long id, String nome) {

    public static Ref de(Usuario u) {
        return u == null ? null : new Ref(u.getId(), u.getNomeCompleto());
    }
}
