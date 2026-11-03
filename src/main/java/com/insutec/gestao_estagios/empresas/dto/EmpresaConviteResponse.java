package com.insutec.gestao_estagios.empresas.dto;

import java.time.Instant;

public record EmpresaConviteResponse(
        Long empresaId,
        String nomeEmpresa,
        String emailDestino,
        String linkAtivacao,
        Instant expiraEm,
        boolean credenciaisEnviadas
) {
    public EmpresaConviteResponse(Long empresaId, String nomeEmpresa, String emailDestino, String linkAtivacao,
                                  Instant expiraEm) {
        this(empresaId, nomeEmpresa, emailDestino, linkAtivacao, expiraEm, false);
    }

    /** O link de ativação vai por email; só volta nesta resposta se o email não seguiu. */
    public EmpresaConviteResponse entregue(boolean enviado) {
        return new EmpresaConviteResponse(empresaId, nomeEmpresa, emailDestino, enviado ? null : linkAtivacao,
                expiraEm, enviado);
    }
}
