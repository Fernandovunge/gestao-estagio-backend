package com.insutec.gestao_estagios.supervisores.dto;

import com.insutec.gestao_estagios.supervisores.entity.Supervisor;

public record SupervisorResponse(
        Long id,
        String nomeCompleto,
        String email,
        String cargo,
        String telefone,
        boolean contaAtiva,
        Long empresaId,
        String nomeEmpresa,
        String departamento,
        String formacao,
        /** O email por confirmar (pedido de mudança; null sem pedido). */
        String emailPendente
) {
    public static SupervisorResponse de(Supervisor supervisor) {
        return new SupervisorResponse(
                supervisor.getId(),
                supervisor.getUsuario().getNomeCompleto(),
                supervisor.getUsuario().getEmail(),
                supervisor.getCargo(),
                supervisor.getUsuario().getTelefone(),
                Boolean.TRUE.equals(supervisor.getUsuario().getContaAtiva()),
                supervisor.getEmpresa().getId(),
                supervisor.getEmpresa().getNome(),
                supervisor.getDepartamento(),
                supervisor.getFormacao(),
                null);
    }

    public SupervisorResponse comEmailPendente(String email) {
        return new SupervisorResponse(id, nomeCompleto, this.email, cargo, telefone, contaAtiva, empresaId, nomeEmpresa,
                departamento, formacao, email);
    }
}
