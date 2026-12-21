package com.insutec.gestao_estagios.anoletivo.dto;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.EtapaAnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.TipoEtapa;

import java.time.LocalDate;
import java.util.List;

/** etapaAtual e diasAteFimEtapa são null quando hoje não cai em nenhuma etapa. */
public record AnoLetivoResponse(
        Long id,
        String designacao,
        LocalDate inicio,
        LocalDate fim,
        boolean ativo,
        List<Etapa> etapas,
        TipoEtapa etapaAtual,
        Integer diasAteFimEtapa,
        Integer metaColocacao,
        /** A data guardada da meta (null quando não se escolheu um dia): é a que o formulário mostra e volta a enviar. */
        LocalDate metaColocacaoData,
        /** A data que vale: a guardada ou, sem ela, o fim da etapa de candidaturas; null sem meta. */
        LocalDate metaDataEfetiva,
        /** Até quando as notas finais do ano têm de estar fechadas; null sem essa data. */
        LocalDate notasFechadasAte
) {
    public record Etapa(TipoEtapa tipo, String nome, LocalDate inicio, LocalDate fim) {
        static Etapa de(EtapaAnoLetivo e) {
            return new Etapa(e.getTipo(), e.getTipo().nome(), e.getInicio(), e.getFim());
        }
    }

    public static AnoLetivoResponse de(AnoLetivo a, EtapaAnoLetivo atual, LocalDate hoje) {
        return new AnoLetivoResponse(a.getId(), a.getDesignacao(), a.getInicio(), a.getFim(),
                Boolean.TRUE.equals(a.getAtivo()),
                a.getEtapas().stream().map(Etapa::de).toList(),
                atual == null ? null : atual.getTipo(),
                atual == null ? null : (int) java.time.temporal.ChronoUnit.DAYS.between(hoje, atual.getFim()),
                a.getMetaColocacao(), a.getMetaColocacao() == null ? null : a.getMetaColocacaoData(), dataDaMeta(a), a.getNotasFechadasAte());
    }

    /** A data guardada ou, sem ela, o fim da etapa de candidaturas; null sem meta. */
    public static LocalDate dataDaMeta(AnoLetivo a) {
        if (a.getMetaColocacao() == null) {
            return null;
        }
        if (a.getMetaColocacaoData() != null) {
            return a.getMetaColocacaoData();
        }
        return a.getEtapas().stream().filter(e -> e.getTipo() == TipoEtapa.CANDIDATURAS)
                .map(EtapaAnoLetivo::getFim).findFirst().orElse(a.getFim());
    }
}
