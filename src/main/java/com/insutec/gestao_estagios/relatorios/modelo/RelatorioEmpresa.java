package com.insutec.gestao_estagios.relatorios.modelo;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Os dados do "Relatório de Acompanhamento de Estágios" da empresa (spec 2026-12-04, secção 4.1). */
public record RelatorioEmpresa(Long empresaId, String nomeEmpresa, String nif, LocalDate de, LocalDate ate, Instant emitidoEm,
                               Sintese sintese, List<Pendencia> pendencias, List<LinhaEstagio> estagios,
                               List<LinhaMovimento> movimento, List<LinhaVaga> vagas) {

    public record Sintese(int emCurso, int iniciados, int concluidos, int interrompidos, int pendencias, int pendenciasProximas) {
    }

    public record Pendencia(String assunto, String referencia, String prazo, boolean alta) {
    }

    /**
     * Um estágio do período (em preparação, em curso, ou terminado no período). {@code area}: a área de formação da vaga;
     * {@code estagio}: o título da vaga, com o departamento do plano (ou o setor do interno) quando o há;
     * {@code assiduidade}: nula sem diário (ou ainda em preparação).
     */
    public record LinhaEstagio(String area, String estagiario, String estagio, String supervisor, LocalDate inicio, LocalDate fim,
                               String estado, Double assiduidade, String observacao) {
    }

    /** periodo/anterior/anoLetivo já formatados ("3", "1 / 2" ou "—"). */
    public record LinhaMovimento(String indicador, String periodo, String anterior, String anoLetivo) {
    }

    public record LinhaVaga(String titulo, String area, int candidaturas, int entrevistas, int ofertas, int aceitacoes, int lugaresPorPreencher) {
    }
}
