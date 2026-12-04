package com.insutec.gestao_estagios.relatorios.coordenacao;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AmbitoTest {

    private static Ambito ambito(Long curso, String nomeCurso) {
        return new Ambito(1L, 7L, "2026/2027", LocalDate.parse("2026-10-01"), LocalDate.parse("2027-07-31"),
                LocalDate.parse("2027-01-15"), curso, nomeCurso, "Marta Coordenadora", Instant.parse("2026-12-04T09:30:00Z"));
    }

    private static List<String> pares(Ambito a) {
        return a.identificacao().stream().map(p -> p[0] + "=" + p[1]).toList();
    }

    @Test
    void identificacaoComTodosOsCursos() {
        assertThat(pares(ambito(null, null))).containsExactly(
                "Âmbito=Ano letivo 2026/2027 — Todos os cursos",
                "Período=1 out. 2026 a 31 jul. 2027",
                "Pedido por=Marta Coordenadora",
                "Emitido em=4 dez. 2026, 10:30");
    }

    @Test
    void identificacaoComUmCurso() {
        assertThat(pares(ambito(3L, "Engenharia Informática")).get(0))
                .isEqualTo("Âmbito=Ano letivo 2026/2027 — Engenharia Informática");
    }

    @Test
    void referencia() {
        assertThat(ambito(null, null).referencia(TipoRelatorioCoordenacao.MAPA)).isEqualTo("RC-M-2026-12");
        assertThat(ambito(null, null).referencia(TipoRelatorioCoordenacao.PAUTA)).isEqualTo("RC-P-2026-12");
    }

    @Test
    void tiposPeloCaminho() {
        assertThat(TipoRelatorioCoordenacao.deCaminho("sem-estagio")).contains(TipoRelatorioCoordenacao.SEM_ESTAGIO);
        assertThat(TipoRelatorioCoordenacao.deCaminho("pauta")).contains(TipoRelatorioCoordenacao.PAUTA);
        assertThat(TipoRelatorioCoordenacao.deCaminho("SEM_ESTAGIO")).isEmpty();
    }
}
