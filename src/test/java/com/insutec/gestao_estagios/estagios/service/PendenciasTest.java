package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagio;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioPronto;
import com.insutec.gestao_estagios.estagios.CenarioEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import static org.assertj.core.api.Assertions.assertThat;

class PendenciasTest {

    private static final SituacaoDocumental VALIDADOS =
            new SituacaoDocumental(true, true, List.of(), List.of(), List.of());
    private static final SituacaoDocumental POR_VALIDAR =
            new SituacaoDocumental(true, false, List.of("BI"), List.of("Declaração com notas"), List.of("Frequência"));

    @Test
    void estagioNovoTemQuatroPendenciasMaisDocumentos() {
        assertThat(Pendencias.de(estagio(1), POR_VALIDAR, false)).containsExactly(
                "Falta o supervisor.",
                "Falta o orientador.",
                "Faltam as datas de início e fim.",
                "Falta o horário e os dias de trabalho.",
                "Falta o local do estágio.",
                "Falta o plano de atividades.",
                "Documentos por validar: BI, Declaração com notas, Frequência");
    }

    @Test
    void completoEValidadoSemPendencias() {
        Estagio e = estagioPronto(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        assertThat(Pendencias.de(e, VALIDADOS, true)).isEmpty();
    }

    @Test
    void internoSemSupervisorNemConfirmacao() {
        Estagio e = estagioPronto(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        e.setSupervisor(null);
        e.setInterno(true);
        e.setHorarioConfirmadoEm(null);
        assertThat(Pendencias.de(e, VALIDADOS, true)).isEmpty();
    }

    @Test
    void semPlanoProntoTemPendencia() {
        Estagio e = estagioPronto(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        assertThat(Pendencias.de(e, VALIDADOS, false)).containsExactly("Falta o plano de atividades.");
        assertThat(Pendencias.daPreparacao(e, false)).containsExactly("Falta o plano de atividades.");
        assertThat(Pendencias.daPreparacao(e, true)).isEmpty();
    }

    @Test
    void atrasadoSoEmPreparacaoDepoisDoInicioComPendencias() {
        Estagio e = estagioPronto(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        List<String> pendentes = List.of("Falta o orientador.");

        assertThat(Pendencias.atrasado(e, pendentes, LocalDate.of(2026, 11, 3))).isTrue();
        assertThat(Pendencias.atrasado(e, pendentes, LocalDate.of(2026, 11, 2))).isFalse();
        assertThat(Pendencias.atrasado(e, List.of(), LocalDate.of(2026, 11, 3))).isFalse();

        e.setEstado(EstadoEstagio.EM_CURSO);
        assertThat(Pendencias.atrasado(e, pendentes, LocalDate.of(2026, 11, 3))).isFalse();
    }

    @Test
    void remotoSemLocalNaoTemPendenciaDeLocal() {
        Estagio e = estagioPronto(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        e.setModalidade(Modalidade.REMOTO);
        e.setLocal(null);
        assertThat(Pendencias.de(e, VALIDADOS, true)).isEmpty();
    }

    @Test
    void estagioDaFase4SemHorarioPrecisaDoHorario() {
        Estagio e = estagioPronto(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        e.setHoraEntrada(null);
        e.setHoraSaida(null);
        assertThat(Pendencias.de(e, VALIDADOS, true)).containsExactly("Falta o horário e os dias de trabalho.");
    }

    @Test
    void externoSemSupervisorNaoTemEssaPendenciaMasPrecisaDoHorarioConfirmado() {
        Estagio e = CenarioEstagio.estagioExterno(1);
        assertThat(Pendencias.de(e, VALIDADOS, true)).containsExactly("Falta o orientador confirmar o horário.");
        e.setHorarioConfirmadoEm(java.time.Instant.parse("2026-11-01T10:00:00Z"));
        assertThat(Pendencias.de(e, VALIDADOS, true)).isEmpty();
    }

    @Test
    void daPreparacaoSoOQueEDaEmpresa() {
        // Sem orientador nem documentos: isso não é da empresa.
        assertThat(Pendencias.daPreparacao(estagio(1), true)).containsExactly(
                "Falta o supervisor.",
                "Faltam as datas de início e fim.",
                "Falta o horário e os dias de trabalho.",
                "Falta o local do estágio.");
        assertThat(Pendencias.daPreparacao(estagioPronto(2, java.time.LocalDate.of(2027, 2, 1), java.time.LocalDate.of(2027, 4, 30)), true)).isEmpty();
    }
}
