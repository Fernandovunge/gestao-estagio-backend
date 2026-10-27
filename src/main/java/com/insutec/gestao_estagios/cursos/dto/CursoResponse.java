package com.insutec.gestao_estagios.cursos.dto;

import com.insutec.gestao_estagios.cursos.entity.Curso;

public record CursoResponse(Long id, String nome, String sigla, boolean ativo) {

    public static CursoResponse de(Curso curso) {
        return new CursoResponse(curso.getId(), curso.getNome(), curso.getSigla(),
                Boolean.TRUE.equals(curso.getAtivo()));
    }
}
