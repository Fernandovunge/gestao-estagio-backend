package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Um estágio visto pelo orientador, pelo supervisor ou pela empresa no painel: o progresso e o que está pendente. */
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
        /** Atividades submetidas por verificar, com a mesma regra dos registos. */
        int atividadesPorValidar,
        boolean horarioPorConfirmar,
        boolean relatorioEntregue,
        EstadoAvaliacao avaliacaoEstado,
        boolean emRisco,
        /** HORAS, ASSIDUIDADE ou ATIVIDADES; null se não está em risco. */
        String motivoRisco,
        /** A ficha da empresa já foi submetida; null se ainda não há avaliação. */
        Boolean fichaSubmetida,
        /** Prazo da ficha da empresa; null sem data de fim. */
        LocalDate prazoFicha,
        /** null sem supervisor. */
        Ref supervisor,
        /** O que falta à empresa preparar; vazia fora de EM_PREPARACAO. */
        List<String> pendencias,
        /** Quando foi feito o pedido de interrupção ainda aberto; null sem pedido. */
        Instant interrupcaoPedidaEm,
        /** Estágio externo registado depois de terminar: sem diário nem prazos; conta as horas declaradas. */
        boolean semAcompanhamento,
        BigDecimal horasDeclaradas,
        /** Sem acompanhamento: o relatório foi devolvido ao estudante (ainda não há nada para classificar). */
        boolean relatorioDevolvido,
        /** No próprio INSUTEC, com o plano do curso (spec 2026-11-23). */
        boolean interno,
        /** Só no interno: o setor do INSUTEC. */
        String setor) {
}
