package com.insutec.gestao_estagios.estatisticas.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Estatísticas de um ano letivo da coordenação (Fase 7 A). Percentagens com 1 casa decimal;
 * percentagens, medianas e médias são {@code null} quando não há dados para as calcular.
 */
public record EstatisticasAnoResponse(
        AnoResumo anoLetivo,
        Resumo resumo,
        List<PorCurso> porCurso,
        Funil funil,
        Empresas empresas,
        Notas notas,
        Horas horas,
        InterrupcoesPorOrigem interrupcoesPorOrigem,
        /** As 5 empresas com mais estágios do ano (criados no ano, sem os interrompidos); o resto soma-se em outras*. */
        List<com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EmpresaEstudantes> estudantesPorEmpresa,
        long outrasEmpresas,
        long outrosEstudantes,
        /** Até 5 empresas pela nota final média das avaliações fechadas dos estágios do ano. */
        List<com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EmpresaNota> melhorDesempenho
) {
    public record AnoResumo(Long id, String designacao, LocalDate inicio, LocalDate fim) {}

    public record Resumo(long procuraram, long colocados, Double taxaColocacao, Integer diasAteEstagio,
                         Double notaMedia, long interrupcoes, Double taxaInterrupcao) {}

    public record PorCurso(Long cursoId, String nome, long procuraram, long colocados, Double taxaColocacao,
                           Integer diasAteEstagio, Double notaMedia, long interrupcoes) {}

    /** internos: estágios internos confirmados no ano (nascem da coordenação, fora do funil das candidaturas). */
    public record Funil(long submetidas, long entrevista, long oferta, long confirmadas, long externosAprovados, long internos) {}

    public record Empresas(long total, List<EmpresaTop> top) {}

    /** interna: a linha da própria instituição (estágios internos). */
    public record EmpresaTop(Long empresaId, String nome, boolean externa, long estagiarios, Double notaMedia, boolean interna) {}

    /**
     * {@code faixas}: as avaliações pela parte inteira da nota em 0–9, 10–13, 14–16 e 17–20 (as da tabela das empresas);
     * {@code distribuicao}: os seis intervalos antigos (exportação CSV).
     */
    public record Notas(long concluidos, long aprovados, Double taxaAprovacao, List<Intervalo> distribuicao, List<Long> faixas) {}

    public record Intervalo(double de, double ate, long total) {}

    public record Horas(Double medianaValidadas, long abaixo80, long registos, long devolvidos, Double taxaDevolvidos) {}

    public record InterrupcoesPorOrigem(long estudante, long empresa, long coordenacao) {}
}
