package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AmbitoMesTest {

    /** Ano de {@code inicio} a {@code fim}, emitido a 4 dez. 2026. */
    private static Ambito ano(String inicio, String fim) {
        return new Ambito(1L, 7L, "2026/2027", LocalDate.parse(inicio), LocalDate.parse(fim), null, null, null, "Marta",
                Instant.parse("2026-12-04T09:30:00Z"));
    }

    @Test
    void semMesUsaOAtual() {
        assertThat(AmbitoService.doMes(ano("2026-09-15", "2027-07-31"), null).mes()).isEqualTo(YearMonth.of(2026, 12));
    }

    @Test
    void semMesNumAnoTerminadoUsaOUltimo() {
        assertThat(AmbitoService.doMes(ano("2025-09-15", "2026-07-31"), null).mes()).isEqualTo(YearMonth.of(2026, 7));
    }

    @Test
    void mesPedido() {
        assertThat(AmbitoService.doMes(ano("2026-09-15", "2027-07-31"), YearMonth.of(2026, 10)).mes()).isEqualTo(YearMonth.of(2026, 10));
    }

    @Test
    void mesForaDoAno() {
        assertThatThrownBy(() -> AmbitoService.doMes(ano("2026-09-15", "2027-07-31"), YearMonth.of(2026, 8)))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O mês tem de estar dentro do ano letivo.");
    }

    @Test
    void mesFuturo() {
        assertThatThrownBy(() -> AmbitoService.doMes(ano("2026-09-15", "2027-07-31"), YearMonth.of(2027, 1)))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O mês não pode ser depois do mês atual.");
    }

    @Test
    void anoPorComecar() {
        assertThatThrownBy(() -> AmbitoService.doMes(ano("2026-12-10", "2027-07-31"), null))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O mês não pode ser depois do mês atual.");
    }
}
