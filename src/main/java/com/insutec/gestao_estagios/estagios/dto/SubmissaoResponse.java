package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.DecisaoAtividade;

import java.time.Instant;
import java.util.List;

/** Uma entrega do estagiário, com os anexos e a decisão do supervisor (se já houver). */
public record SubmissaoResponse(
        int numero,
        String descricao,
        Instant submetidaEm,
        List<Anexo> anexos,
        DecisaoAtividade decisao,
        String comentario,
        Ref decididaPor,
        Instant decididaEm) {

    public record Anexo(Long ficheiroId, String nome, String tipo, long tamanho) {
    }
}
