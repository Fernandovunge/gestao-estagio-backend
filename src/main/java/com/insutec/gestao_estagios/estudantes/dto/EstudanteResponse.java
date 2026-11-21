package com.insutec.gestao_estagios.estudantes.dto;

public record EstudanteResponse(
        Long id,
        String nomeCompleto,
        String email,
        String numeroEstudante,
        boolean contaAtiva,
        Long cursoId,
        String cursoNome,
        Short anoCurricular,
        String telefone,
        String numeroBi,
        String turma,
        String turno,
        String emergenciaNome,
        String emergenciaParentesco,
        String emergenciaTelefone,
        String emailPendente
) {}
