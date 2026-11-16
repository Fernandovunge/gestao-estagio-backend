package com.insutec.gestao_estagios.estagios.dto;

import java.time.Instant;
import java.util.List;

public record PlanoModeloResponse(
        Long id,
        String nome,
        String descricao,
        boolean ativo,
        List<Item> atividades,
        Instant atualizadoEm) {

    public record Item(Long id, int ordem, String titulo, String descricao, int diaPrazo) {
    }
}
