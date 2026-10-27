package com.insutec.gestao_estagios.documentos.dto;

import java.util.List;

public record ResultadoLoteResponse(int validados, List<Ignorado> ignorados) {

    public record Ignorado(Long id, String motivo) {
    }
}
