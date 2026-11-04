package com.insutec.gestao_estagios.identity.dto;

import com.insutec.gestao_estagios.identity.service.ContaService;

/**
 * A senha temporária vai por email ao dono; só volta nesta resposta se o email não seguiu
 * (credenciaisEnviadas = false).
 */
public record ContaCriadaResponse(
        Long id,
        String nomeCompleto,
        String email,
        String papel,
        String senhaTemporaria,
        boolean credenciaisEnviadas
) {
    public static ContaCriadaResponse de(ContaService.ContaCriada criada, String papel) {
        return new ContaCriadaResponse(
                criada.usuario().getId(),
                criada.usuario().getNomeCompleto(),
                criada.usuario().getEmail(),
                papel,
                criada.senhaTemporaria(),
                false);
    }

    /** Resposta depois da tentativa de envio: com o email enviado, a senha sai da resposta. */
    public ContaCriadaResponse entregue(boolean enviado) {
        return new ContaCriadaResponse(id, nomeCompleto, email, papel, enviado ? null : senhaTemporaria, enviado);
    }
}
