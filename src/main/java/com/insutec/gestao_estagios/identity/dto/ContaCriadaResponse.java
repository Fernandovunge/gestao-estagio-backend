package com.insutec.gestao_estagios.identity.dto;

import com.insutec.gestao_estagios.identity.service.ContaService;

/** A senha temporária só é devolvida nesta resposta. */
public record ContaCriadaResponse(
        Long id,
        String nomeCompleto,
        String email,
        String papel,
        String senhaTemporaria
) {
    public static ContaCriadaResponse de(ContaService.ContaCriada criada, String papel) {
        return new ContaCriadaResponse(
                criada.usuario().getId(),
                criada.usuario().getNomeCompleto(),
                criada.usuario().getEmail(),
                papel,
                criada.senhaTemporaria());
    }
}
