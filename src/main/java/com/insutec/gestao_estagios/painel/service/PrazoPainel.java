package com.insutec.gestao_estagios.painel.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.EtapaAnoLetivo;
import com.insutec.gestao_estagios.anoletivo.service.AnoLetivoService;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Optional;

/**
 * O próximo prazo comum do painel: o fim da etapa em curso (Registo ou Candidaturas) ou, entre etapas, o início da
 * próxima; depois delas, o dia das notas fechadas, se houver. {@code tipo}: REGISTO_DOCUMENTACAO, CANDIDATURAS ou
 * {@value #NOTAS_FECHADAS}.
 */
public record PrazoPainel(String tipo, LocalDate data, boolean emCurso, int dias) {

    public static final String NOTAS_FECHADAS = "NOTAS_FECHADAS";

    public static Optional<PrazoPainel> de(AnoLetivo ano, LocalDate hoje) {
        Optional<EtapaAnoLetivo> atual = AnoLetivoService.etapaAtual(ano, hoje);
        if (atual.isPresent()) {
            EtapaAnoLetivo e = atual.get();
            return Optional.of(new PrazoPainel(e.getTipo().name(), e.getFim(), true, dias(hoje, e.getFim())));
        }
        Optional<PrazoPainel> proxima = ano.getEtapas().stream()
                .filter(e -> e.getInicio().isAfter(hoje))
                .min(Comparator.comparing(EtapaAnoLetivo::getInicio))
                .map(e -> new PrazoPainel(e.getTipo().name(), e.getInicio(), false, dias(hoje, e.getInicio())));
        if (proxima.isPresent()) {
            return proxima;
        }
        LocalDate notas = ano.getNotasFechadasAte();
        if (notas != null && !hoje.isAfter(notas)) {
            return Optional.of(new PrazoPainel(NOTAS_FECHADAS, notas, true, dias(hoje, notas)));
        }
        return Optional.empty();
    }

    private static int dias(LocalDate de, LocalDate ate) {
        return (int) ChronoUnit.DAYS.between(de, ate);
    }
}
