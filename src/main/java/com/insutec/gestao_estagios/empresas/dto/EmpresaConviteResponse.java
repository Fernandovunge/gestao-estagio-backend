package com.insutec.gestao_estagios.empresas.dto;

import java.time.Instant;

public record EmpresaConviteResponse(
        Long empresaId,
        String nomeEmpresa,
        String emailDestino,
        String linkAtivacao,
        Instant expiraEm
) {
}
