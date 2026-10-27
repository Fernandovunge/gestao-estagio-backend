package com.insutec.gestao_estagios.estudantes.dto;

public record EstudanteResponse(
        Long id,
        String nomeCompleto,
        String email,
        String numeroEstudante,
        boolean contaAtiva
) {}
