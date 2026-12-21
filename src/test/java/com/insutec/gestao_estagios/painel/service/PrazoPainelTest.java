package com.insutec.gestao_estagios.painel.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.EtapaAnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.TipoEtapa;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class PrazoPainelTest {

    private static AnoLetivo ano() {
        AnoLetivo a = new AnoLetivo();
        a.setInicio(LocalDate.of(2026, 9, 1));
        a.setFim(LocalDate.of(2027, 7, 31));
        a.getEtapas().add(etapa(TipoEtapa.REGISTO_DOCUMENTACAO, "2026-09-01", "2026-10-15"));
        a.getEtapas().add(etapa(TipoEtapa.CANDIDATURAS, "2026-11-01", "2026-12-31"));
        return a;
    }

    private static EtapaAnoLetivo etapa(TipoEtapa tipo, String inicio, String fim) {
        EtapaAnoLetivo e = new EtapaAnoLetivo();
        e.setTipo(tipo);
        e.setInicio(LocalDate.parse(inicio));
        e.setFim(LocalDate.parse(fim));
        return e;
    }

    @Test
    void emEtapa_oFimDaEtapa() {
        assertThat(PrazoPainel.de(ano(), LocalDate.of(2026, 12, 21)))
                .contains(new PrazoPainel(TipoEtapa.CANDIDATURAS, LocalDate.of(2026, 12, 31), true, 10));
    }

    @Test
    void entreEtapas_aProxima() {
        assertThat(PrazoPainel.de(ano(), LocalDate.of(2026, 10, 20)))
                .contains(new PrazoPainel(TipoEtapa.CANDIDATURAS, LocalDate.of(2026, 11, 1), false, 12));
    }

    @Test
    void depoisDaUltima_vazio() {
        assertThat(PrazoPainel.de(ano(), LocalDate.of(2027, 1, 5))).isEmpty();
    }

    @Test
    void etapasSobrepostas_aQueComecouMaisTarde() {
        AnoLetivo a = ano();
        a.getEtapas().add(etapa(TipoEtapa.PREPARACAO, "2026-12-15", "2027-01-20"));
        assertThat(PrazoPainel.de(a, LocalDate.of(2026, 12, 21)))
                .contains(new PrazoPainel(TipoEtapa.PREPARACAO, LocalDate.of(2027, 1, 20), true, 30));
    }
}
