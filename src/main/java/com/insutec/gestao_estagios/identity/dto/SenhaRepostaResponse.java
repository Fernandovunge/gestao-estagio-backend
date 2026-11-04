package com.insutec.gestao_estagios.identity.dto;

/** A nova senha vai por email; só volta nesta resposta se o email não seguiu. */
public record SenhaRepostaResponse(Long usuarioId, String senhaTemporaria, boolean credenciaisEnviadas) {

    public SenhaRepostaResponse(Long usuarioId, String senhaTemporaria) {
        this(usuarioId, senhaTemporaria, false);
    }

    public SenhaRepostaResponse entregue(boolean enviado) {
        return new SenhaRepostaResponse(usuarioId, enviado ? null : senhaTemporaria, enviado);
    }
}
