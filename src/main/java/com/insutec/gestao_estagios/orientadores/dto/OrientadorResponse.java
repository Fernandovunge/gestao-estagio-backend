package com.insutec.gestao_estagios.orientadores.dto;

import com.insutec.gestao_estagios.orientadores.entity.Orientador;

public record OrientadorResponse(
        Long id,
        String nomeCompleto,
        String email,
        String departamento,
        boolean contaAtiva,
        /** Estágios em preparação ou em curso que acompanha. */
        long estagiosAtivos,
        String telefone,
        String areaEspecialidade,
        String emailPendente
) {
    public static OrientadorResponse de(Orientador orientador) {
        return de(orientador, 0);
    }

    public static OrientadorResponse de(Orientador orientador, long estagiosAtivos) {
        return new OrientadorResponse(
                orientador.getId(),
                orientador.getUsuario().getNomeCompleto(),
                orientador.getUsuario().getEmail(),
                orientador.getDepartamento(),
                Boolean.TRUE.equals(orientador.getUsuario().getContaAtiva()),
                estagiosAtivos,
                orientador.getUsuario().getTelefone(),
                orientador.getAreaEspecialidade(),
                null);
    }

    public OrientadorResponse comEmailPendente(String email) {
        return new OrientadorResponse(id, nomeCompleto, this.email, departamento, contaAtiva, estagiosAtivos, telefone,
                areaEspecialidade, email);
    }
}
