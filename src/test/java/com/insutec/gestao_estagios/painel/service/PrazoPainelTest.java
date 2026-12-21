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
                .contains(new PrazoPainel("CANDIDATURAS", LocalDate.of(2026, 12, 31), true, 10));
    }

    @Test
    void entreEtapas_aProxima() {
        assertThat(PrazoPainel.de(ano(), LocalDate.of(2026, 10, 20)))
                .contains(new PrazoPainel("CANDIDATURAS", LocalDate.of(2026, 11, 1), false, 12));
    }

    @Test
    void depoisDaUltima_semNotas_vazio() {
        assertThat(PrazoPainel.de(ano(), LocalDate.of(2027, 1, 5))).isEmpty();
    }

    @Test
    void depoisDasCandidaturas_comNotas_oPrazoDasNotas() {
        AnoLetivo a = ano();
        a.setNotasFechadasAte(LocalDate.of(2027, 7, 20));
        assertThat(PrazoPainel.de(a, LocalDate.of(2027, 7, 10)))
                .contains(new PrazoPainel("NOTAS_FECHADAS", LocalDate.of(2027, 7, 20), true, 10));
        assertThat(PrazoPainel.de(a, LocalDate.of(2027, 7, 20))).map(PrazoPainel::dias).contains(0);
    }

    @Test
    void depoisDasNotas_vazio() {
        AnoLetivo a = ano();
        a.setNotasFechadasAte(LocalDate.of(2027, 7, 20));
        assertThat(PrazoPainel.de(a, LocalDate.of(2027, 7, 21))).isEmpty();
    }

    @Test
    void comNotas_noRegisto_continuaOFimDoRegisto() {
        AnoLetivo a = ano();
        a.setNotasFechadasAte(LocalDate.of(2027, 7, 20));
        assertThat(PrazoPainel.de(a, LocalDate.of(2026, 9, 10)))
                .contains(new PrazoPainel("REGISTO_DOCUMENTACAO", LocalDate.of(2026, 10, 15), true, 35));
    }

    @Test
    void etapasSobrepostas_aQueComecouMaisTarde() {
        AnoLetivo a = ano();
        a.getEtapas().get(1).setInicio(LocalDate.of(2026, 10, 1));
        assertThat(PrazoPainel.de(a, LocalDate.of(2026, 10, 10))).map(PrazoPainel::tipo).contains("CANDIDATURAS");
    }
}
