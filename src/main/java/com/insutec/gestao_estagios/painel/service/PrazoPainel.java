package com.insutec.gestao_estagios.painel.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.EtapaAnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.TipoEtapa;
import com.insutec.gestao_estagios.anoletivo.service.AnoLetivoService;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Optional;

/**
 * O próximo prazo do painel: o fim da etapa em curso ou, entre etapas, o início da próxima.
 */
public record PrazoPainel(TipoEtapa etapa, LocalDate data, boolean emCurso, int dias) {

    public static Optional<PrazoPainel> de(AnoLetivo ano, LocalDate hoje) {
        Optional<EtapaAnoLetivo> atual = AnoLetivoService.etapaAtual(ano, hoje);
        if (atual.isPresent()) {
            EtapaAnoLetivo e = atual.get();
            return Optional.of(new PrazoPainel(e.getTipo(), e.getFim(), true, dias(hoje, e.getFim())));
        }
        return ano.getEtapas().stream()
                .filter(e -> e.getInicio().isAfter(hoje))
                .min(Comparator.comparing(EtapaAnoLetivo::getInicio))
                .map(e -> new PrazoPainel(e.getTipo(), e.getInicio(), false, dias(hoje, e.getInicio())));
    }

    private static int dias(LocalDate de, LocalDate ate) {
        return (int) ChronoUnit.DAYS.between(de, ate);
    }
}
