package com.insutec.gestao_estagios.estudantes.dto;

/** A senha temporária só é devolvida nesta resposta. */
public record EstudanteRegistadoResponse(
        Long id,
        String nomeCompleto,
        String email,
        String numeroEstudante,
        boolean contaAtiva,
        Long cursoId,
        String cursoNome,
        Short anoCurricular,
        String senhaTemporaria
) {}
