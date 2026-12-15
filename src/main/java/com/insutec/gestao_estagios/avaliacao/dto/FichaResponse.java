package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.avaliacao.entity.CriterioFicha;
import com.insutec.gestao_estagios.empresas.entity.TipoEmpresa;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.dto.ResumoResponse;
import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/** Ficha oficial: cabeçalho, critérios, sugestões e prova. */
public record FichaResponse(
        String nomeEstudante,
        String numeroEstudante,
        Ref empresa,
        TipoEmpresa tipo,
        String setorAtividade,
        String localidade,
        Ref supervisor,
        BigDecimal horasTotal,
        Map<CriterioFicha, Integer> criterios,
        Integer sugestaoAssiduidade,
        Integer sugestaoPontualidade,
        ProvaPresenca prova,
        /** Plano de atividades: prova ao lado das sugestões; não entra na nota. */
        ResumoResponse.Atividades atividades,
        String comentario,
        BigDecimal resultado,
        Instant submetidaEm,
        boolean foraDoPrazo,
        LocalDate prazo,
        /** Estágio externo: a ficha chega em PDF assinado e o orientador transcreve as notas. */
        boolean externo,
        FicheiroResponse ficheiro,
        /** Estágio interno: o professor-orientador preenche a ficha diretamente (sem PDF), spec 2026-11-23. */
        boolean interno) {
}
