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
        InterrupcoesPorOrigem interrupcoesPorOrigem
) {
    public record AnoResumo(Long id, String designacao, LocalDate inicio, LocalDate fim) {}

    public record Resumo(long procuraram, long colocados, Double taxaColocacao, Integer diasAteEstagio,
                         Double notaMedia, long interrupcoes, Double taxaInterrupcao) {}

    public record PorCurso(Long cursoId, String nome, long procuraram, long colocados, Double taxaColocacao,
                           Integer diasAteEstagio, Double notaMedia, long interrupcoes) {}

    public record Funil(long submetidas, long entrevista, long oferta, long confirmadas, long externosAprovados) {}

    public record Empresas(long total, List<EmpresaTop> top) {}

    public record EmpresaTop(Long empresaId, String nome, boolean externa, long estagiarios, Double notaMedia) {}

    public record Notas(long concluidos, long aprovados, Double taxaAprovacao, List<Intervalo> distribuicao) {}

    public record Intervalo(double de, double ate, long total) {}

    public record Horas(Double medianaValidadas, long abaixo80, long registos, long devolvidos, Double taxaDevolvidos) {}

    public record InterrupcoesPorOrigem(long estudante, long empresa, long coordenacao) {}
}
