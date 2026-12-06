package com.insutec.gestao_estagios.cartas.dto;

import com.insutec.gestao_estagios.cartas.entity.CoordenadorCurso;

import java.util.Comparator;
import java.util.List;

/** Um coordenador de curso; {@code cursos} por ordem de nome. */
public record CoordenadorCursoResponse(Long id, String nomeCompleto, String email, String titulo, String cargo, List<Curso> cursos,
                                       boolean ativo, boolean temAssinatura) {

    public record Curso(Long id, String nome) {
    }

    public static CoordenadorCursoResponse de(CoordenadorCurso c) {
        return new CoordenadorCursoResponse(c.getId(), c.getUsuario().getNomeCompleto(), c.getUsuario().getEmail(), c.getTitulo(),
                c.getCargo(), c.getCursos().stream().map(k -> new Curso(k.getId(), k.getNome()))
                .sorted(Comparator.comparing(Curso::nome)).toList(),
                Boolean.TRUE.equals(c.getUsuario().getContaAtiva()), c.getAssinatura() != null);
    }
}
