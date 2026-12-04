package com.insutec.gestao_estagios.empresas.dto;

import java.time.Instant;

public record EmpresaConviteResponse(
        Long empresaId,
        String nomeEmpresa,
        String emailDestino,
        String linkAtivacao,
        Instant expiraEm,
        boolean credenciaisEnviadas,
        /** true: a empresa escolheu a senha no registo e a conta ficou ativa na aprovação (sem link nem prazo). */
        boolean contaAtiva
) {
    /** Convite: a empresa (registada antes de 2026-12-04) ainda define a senha pelo link. */
    public EmpresaConviteResponse(Long empresaId, String nomeEmpresa, String emailDestino, String linkAtivacao,
                                  Instant expiraEm) {
        this(empresaId, nomeEmpresa, emailDestino, linkAtivacao, expiraEm, false, false);
    }

    /** A conta ficou ativa na aprovação: a empresa entra com a senha que escolheu no registo. */
    public static EmpresaConviteResponse ativada(Long empresaId, String nomeEmpresa, String emailDestino) {
        return new EmpresaConviteResponse(empresaId, nomeEmpresa, emailDestino, null, null, false, true);
    }

    /** O link de ativação (ou o aviso de aprovação) vai por email; o link só volta nesta resposta se o email não seguiu. */
    public EmpresaConviteResponse entregue(boolean enviado) {
        return new EmpresaConviteResponse(empresaId, nomeEmpresa, emailDestino, enviado ? null : linkAtivacao,
                expiraEm, enviado, contaAtiva);
    }
}
