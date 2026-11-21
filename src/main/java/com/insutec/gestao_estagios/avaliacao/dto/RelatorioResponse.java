package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;

import java.time.Instant;
import java.time.LocalDate;

public record RelatorioResponse(
        TipoRelatorio tipo,
        FicheiroResponse ficheiro,
        Instant entregueEm,
        boolean noPrazo,
        LocalDate prazo,
        String comentarioOrientador,
        Instant comentadoEm,
        /** Estágio sem acompanhamento: o orientador devolveu o relatório e espera a nova versão. */
        Instant devolvidoEm,
        String motivoDevolucao) {
}
