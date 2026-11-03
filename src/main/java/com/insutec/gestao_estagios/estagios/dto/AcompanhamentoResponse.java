package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Um estágio visto pelo orientador no painel: o progresso e o que está pendente. */
public record AcompanhamentoResponse(
        Long estagioId,
        Ref estudante,
        String numeroEstudante,
        String cursoNome,
        Ref empresa,
        boolean externo,
        EstadoEstagio estado,
        LocalDate dataInicio,
        LocalDate dataFim,
        BigDecimal horasValidadas,
        /** Horas do período inteiro (horas semanais × dias ÷ 7). */
        BigDecimal horasPrevistas,
        /** Horas esperadas até hoje, pelo tempo decorrido. */
        BigDecimal horasEsperadas,
        Double assiduidade,
        /** Submetidos por decidir: para o supervisor, todos; para o orientador, só no externo (0 nos outros). */
        int registosPorValidar,
        boolean horarioPorConfirmar,
        boolean relatorioEntregue,
        EstadoAvaliacao avaliacaoEstado,
        boolean emRisco,
        /** HORAS ou ASSIDUIDADE; null se não está em risco. */
        String motivoRisco,
        /** A ficha da empresa já foi submetida; null se ainda não há avaliação. */
        Boolean fichaSubmetida,
        /** Prazo da ficha da empresa; null sem data de fim. */
        LocalDate prazoFicha) {
}
