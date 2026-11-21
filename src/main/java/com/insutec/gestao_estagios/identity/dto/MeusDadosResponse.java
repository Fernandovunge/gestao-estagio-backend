package com.insutec.gestao_estagios.identity.dto;

/** "A minha conta": o que a pessoa vê de si; os campos que não se aplicam ao papel vêm a null. */
public record MeusDadosResponse(
        String nomeCompleto,
        String email,
        String emailPendente,
        String telefone,
        String papel,
        String formacao,
        String departamento,
        String cargo,
        String areaEspecialidade,
        String emergenciaNome,
        String emergenciaParentesco,
        String emergenciaTelefone,
        String turma,
        String turno
) {
}
