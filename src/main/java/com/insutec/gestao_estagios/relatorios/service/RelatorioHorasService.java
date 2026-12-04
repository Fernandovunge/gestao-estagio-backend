package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.service.AcompanhamentoService;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioHorasRepository;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioHorasRepository.EstagioHoras;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Os dados da Assiduidade e Cumprimento de Horas: os estágios do ano em curso, concluídos ou interrompidos, com as horas
 * exigidas (80, ou as do plano do curso no interno), as cumpridas e a assiduidade do acompanhamento.
 */
@Component
public class RelatorioHorasService {

    /** O limite do acompanhamento e do relatório da empresa. */
    public static final double ASSIDUIDADE_MINIMA = 85.0;
    public static final String CONCLUIDO = "Concluído";
    public static final String INTERROMPIDO = "Interrompido";

    /**
     * {@code cumprimento}: cumpridas ÷ exigidas, em % inteiros, no máximo 100 (as horas a mais veem-se nas cumpridas).
     * {@code assiduidade}: null sem acompanhamento.
     */
    public record LinhaHoras(String numero, String estudante, String curso, String entidade, String estado, BigDecimal exigidas,
                             BigDecimal cumpridas, int cumprimento, Double assiduidade) {

        public boolean alertaCumprimento() {
            return CONCLUIDO.equals(estado) && cumprimento < 100;
        }

        /** Num estágio interrompido a assiduidade não fica a vermelho: o estudante já saiu. */
        public boolean alertaAssiduidade() {
            return !INTERROMPIDO.equals(estado) && assiduidade != null && assiduidade < ASSIDUIDADE_MINIMA;
        }
    }

    private final RelatorioHorasRepository repositorio;
    private final AcompanhamentoService acompanhamento;
    private final AvaliacaoProperties avaliacao;

    public RelatorioHorasService(RelatorioHorasRepository repositorio, AcompanhamentoService acompanhamento, AvaliacaoProperties avaliacao) {
        this.repositorio = repositorio;
        this.acompanhamento = acompanhamento;
        this.avaliacao = avaliacao;
    }

    @Transactional(readOnly = true)
    public List<LinhaHoras> recolher(Ambito a) {
        List<EstagioHoras> base = repositorio.estagios(a);

        Map<Long, AcompanhamentoResponse> porId = acompanhamento.dosEstagios(base.stream().map(EstagioHoras::id).toList()).stream()
                .collect(Collectors.toMap(AcompanhamentoResponse::estagioId, Function.identity()));
        BigDecimal minimas = BigDecimal.valueOf(avaliacao.getHorasMinimas());
        List<LinhaHoras> linhas = new ArrayList<>();
        for (EstagioHoras b : base) {
            AcompanhamentoResponse r = porId.get(b.id());
            BigDecimal exigidas = b.interno() && b.plano() != null && b.plano().compareTo(minimas) > 0 ? b.plano() : minimas;
            BigDecimal cumpridas;
            if (b.fechada() != null) {
                cumpridas = b.fechada();
            } else if (b.semAcompanhamento()) {
                cumpridas = b.declaradas() == null ? BigDecimal.ZERO : b.declaradas();
            } else {
                cumpridas = r == null || r.horasValidadas() == null ? BigDecimal.ZERO : r.horasValidadas();
            }
            int cumprimento = Math.min(100, cumpridas.multiply(BigDecimal.valueOf(100)).divide(exigidas, 0, RoundingMode.HALF_UP).intValue());
            Double assiduidade = b.semAcompanhamento() || r == null ? null : r.assiduidade();
            linhas.add(new LinhaHoras(b.numero(), b.estudante(), b.curso() == null ? RelatorioPautaService.SEM_CURSO : b.curso(), b.entidade(),
                    estado(b.estado()), exigidas, cumpridas, cumprimento, assiduidade));
        }
        return linhas;
    }

    private static String estado(String e) {
        return switch (e) {
            case "EM_CURSO" -> "Em curso";
            case "CONCLUIDO" -> CONCLUIDO;
            default -> INTERROMPIDO;
        };
    }
}
