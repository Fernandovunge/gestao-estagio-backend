package com.insutec.gestao_estagios.documentos.dto;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;

/** Estudante ativo que ainda não tem o documento de um tipo. */
public record EstudanteSemDocumentoResponse(Long id, String nome, String numeroEstudante, String cursoNome,
                                            Short anoCurricular) {
    public static EstudanteSemDocumentoResponse de(Estudante e) {
        return new EstudanteSemDocumentoResponse(e.getId(), e.getUsuario().getNomeCompleto(), e.getNumeroEstudante(),
                e.getCurso() == null ? null : e.getCurso().getNome(), e.getAnoCurricular());
    }
}
