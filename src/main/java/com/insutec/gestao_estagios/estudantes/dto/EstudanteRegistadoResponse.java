package com.insutec.gestao_estagios.estudantes.dto;

/** A senha temporária vai por email; só volta nesta resposta se o email não seguiu. */
public record EstudanteRegistadoResponse(
        Long id,
        String nomeCompleto,
        String email,
        String numeroEstudante,
        boolean contaAtiva,
        Long cursoId,
        String cursoNome,
        Short anoCurricular,
        String senhaTemporaria,
        boolean credenciaisEnviadas
) {
    public EstudanteRegistadoResponse(Long id, String nomeCompleto, String email, String numeroEstudante,
                                      boolean contaAtiva, Long cursoId, String cursoNome, Short anoCurricular,
                                      String senhaTemporaria) {
        this(id, nomeCompleto, email, numeroEstudante, contaAtiva, cursoId, cursoNome, anoCurricular,
                senhaTemporaria, false);
    }

    /** Com o email enviado, a senha sai da resposta. */
    public EstudanteRegistadoResponse entregue(boolean enviado) {
        return new EstudanteRegistadoResponse(id, nomeCompleto, email, numeroEstudante, contaAtiva, cursoId,
                cursoNome, anoCurricular, enviado ? null : senhaTemporaria, enviado);
    }
}
