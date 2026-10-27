package com.insutec.gestao_estagios.orientadores.dto;

import com.insutec.gestao_estagios.orientadores.entity.Orientador;

public record OrientadorResponse(
        Long id,
        String nomeCompleto,
        String email,
        String departamento,
        boolean contaAtiva
) {
    public static OrientadorResponse de(Orientador orientador) {
        return new OrientadorResponse(
                orientador.getId(),
                orientador.getUsuario().getNomeCompleto(),
                orientador.getUsuario().getEmail(),
                orientador.getDepartamento(),
                Boolean.TRUE.equals(orientador.getUsuario().getContaAtiva()));
    }
}
