package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.ResumoResponse;
import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.EstadoTarefa;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.entity.Tarefa;
import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ResumoEstagioTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 11, 2);   // segunda
    private static final LocalDate HOJE = LocalDate.of(2026, 11, 11);    // quarta
    private static final Instant AGORA = Instant.parse("2026-11-11T10:00:00Z");
    private static final EnumSet<DayOfWeek> SEG_SEX = EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);
    private final EstagiosProperties props = new EstagiosProperties();

    private static RegistoDiario registo(LocalDate data, EstadoRegisto estado, String horas) {
        RegistoDiario r = new RegistoDiario();
        r.setData(data);
        r.setEstado(estado);
        r.setHoras(new BigDecimal(horas));
        r.setNoPrazo(true);
        return r;
    }

    private static DiaEspecial especial(LocalDate data, TipoDiaEspecial tipo) {
        DiaEspecial d = new DiaEspecial();
        d.setData(data);
        d.setTipo(tipo);
        return d;
    }

    private static LocalDate nov(int dia) {
        return LocalDate.of(2026, 11, dia);
    }

    private ResumoResponse calcular(LocalDate inicio, LocalDate fim, List<RegistoDiario> registos,
                                    List<DiaEspecial> especiais, List<Tarefa> tarefas) {
        return calcularInterrompido(inicio, fim, null, registos, especiais, tarefas);
    }

    private ResumoResponse calcularInterrompido(LocalDate inicio, LocalDate fim, LocalDate interrompidoEm,
                                                List<RegistoDiario> registos, List<DiaEspecial> especiais,
                                                List<Tarefa> tarefas) {
        return ResumoEstagio.calcular(new ResumoEstagio.Dados(inicio, fim, interrompidoEm, SEG_SEX, new BigDecimal("40"), registos,
                especiais, tarefas, 2), HOJE, AGORA, props);
    }

    @Test
    void interrompidoParaNaVesperaDaInterrupcao() {
        // interrompido na sexta 6: contam os dias 2 a 5
        ResumoResponse r = calcularInterrompido(INICIO, LocalDate.of(2027, 1, 29), nov(6), List.of(), List.of(), List.of());

        assertThat(r.diasPrevistos()).isEqualTo(4);
        assertThat(r.diasEmFalta()).isEqualTo(4);
        assertThat(r.horasPrevistas()).isEqualByComparingTo("22.9"); // 40 × 4 / 7
    }

    @Test
    void semanaEMeiaContasFechadas() {
        List<RegistoDiario> registos = new ArrayList<>();
        for (int d : new int[]{2, 3, 4, 6, 9, 10}) {
            registos.add(registo(nov(d), EstadoRegisto.VALIDADO, "8"));
        }
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29), registos,
                List.of(especial(nov(11), TipoDiaEspecial.FERIADO_DISPENSA)), List.of());

        assertThat(r.diasPrevistos()).isEqualTo(7);
        assertThat(r.diasComRegisto()).isEqualTo(6);
        assertThat(r.diasEmFalta()).isEqualTo(1);
        assertThat(r.assiduidade()).isEqualTo(85.7);
        assertThat(r.pontualidade()).isEqualTo(100.0);
        assertThat(r.horasValidadas()).isEqualByComparingTo("48");
        assertThat(r.horasPrevistas()).isEqualByComparingTo("57.1"); // 40 × 10 dias / 7
        assertThat(r.observacoes()).isEqualTo(2);
    }

    @Test
    void diasAindaNoPrazoNaoSaoFalta() {
        List<RegistoDiario> registos = new ArrayList<>();
        for (int d : new int[]{2, 3, 4, 5, 6}) {
            registos.add(registo(nov(d), EstadoRegisto.SUBMETIDO, "8"));
        }
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29), registos, List.of(), List.of());

        assertThat(r.diasPrevistos()).isEqualTo(8);
        assertThat(r.diasEmFalta()).isZero(); // 9, 10 e 11 ainda no prazo
        assertThat(r.assiduidade()).isEqualTo(100.0);
        assertThat(r.horasValidadas()).isEqualByComparingTo("0");
        assertThat(r.horasSubmetidas()).isEqualByComparingTo("40");
    }

    @Test
    void faltaJustificadaNaoConta() {
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29), List.of(),
                List.of(especial(nov(3), TipoDiaEspecial.FALTA_JUSTIFICADA)), List.of());

        assertThat(r.faltasJustificadas()).isEqualTo(1);
        assertThat(r.diasPrevistos()).isEqualTo(7);
        assertThat(r.diasEmFalta()).isEqualTo(4); // 2, 4, 5, 6 (9, 10, 11 ainda no prazo)
    }

    @Test
    void sabadoContaComoHorasExtra() {
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29),
                List.of(registo(nov(7), EstadoRegisto.VALIDADO, "4.5")), List.of(), List.of());

        assertThat(r.horasExtra()).isEqualByComparingTo("4.5");
        assertThat(r.diasComRegisto()).isZero();
    }

    @Test
    void devolvidoExpiradoContaComoFaltaENaoCorrigido() {
        RegistoDiario expirado = registo(nov(3), EstadoRegisto.DEVOLVIDO, "8");
        expirado.setDevolvidoEm(Instant.parse("2026-11-04T10:00:00Z")); // prazo até 07/11
        RegistoDiario aCorrigir = registo(nov(10), EstadoRegisto.DEVOLVIDO, "8");
        aCorrigir.setDevolvidoEm(Instant.parse("2026-11-11T09:00:00Z"));

        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29), List.of(expirado, aCorrigir), List.of(), List.of());

        assertThat(r.registos().devolvidos()).isEqualTo(2);
        assertThat(r.registos().devolvidosNaoCorrigidos()).isEqualTo(1);
        assertThat(r.diasComRegisto()).isEqualTo(1);
        assertThat(r.diasEmFalta()).isEqualTo(5); // 2, 3, 4, 5, 6
    }

    @Test
    void semInicioEfetivoTudoZero() {
        ResumoResponse r = calcular(null, LocalDate.of(2027, 1, 29), List.of(), List.of(), List.of());

        assertThat(r.diasPrevistos()).isZero();
        assertThat(r.assiduidade()).isNull();
        assertThat(r.pontualidade()).isNull();
        assertThat(r.horasPrevistas()).isEqualByComparingTo("0");
    }

    @Test
    void fimNoPassadoParaNaDataFim() {
        ResumoResponse r = calcular(INICIO, nov(6), List.of(), List.of(), List.of());

        assertThat(r.diasPrevistos()).isEqualTo(5);
        assertThat(r.diasEmFalta()).isEqualTo(5);
        assertThat(r.horasPrevistas()).isEqualByComparingTo("28.6"); // 40 × 5 / 7
    }

    @Test
    void todosEspeciaisAssiduidadeNull() {
        List<DiaEspecial> especiais = new ArrayList<>();
        for (int d : new int[]{2, 3, 4, 5, 6, 9, 10, 11}) {
            especiais.add(especial(nov(d), TipoDiaEspecial.FERIADO_DISPENSA));
        }
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29), List.of(), especiais, List.of());

        assertThat(r.diasPrevistos()).isZero();
        assertThat(r.assiduidade()).isNull();
    }

    @Test
    void abertoNaoContaComoPresenca() {
        RegistoDiario aberto = registo(nov(10), EstadoRegisto.ABERTO, "8");
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29), List.of(aberto), List.of(), List.of());

        assertThat(r.diasComRegisto()).isZero();
    }

    @Test
    void faltaContaComoFalta() {
        RegistoDiario falta = registo(nov(3), EstadoRegisto.FALTA, "8");
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29), List.of(falta), List.of(), List.of());

        assertThat(r.diasComRegisto()).isZero();
        assertThat(r.diasEmFalta()).isEqualTo(5); // 2 a 6, incluindo o dia 3 marcado como falta
    }

    @Test
    void abertoComHorasNullNaoRebentaAsSomas() {
        RegistoDiario aberto = registo(nov(11), EstadoRegisto.ABERTO, "1");
        aberto.setHoras(null);
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29),
                List.of(aberto, registo(nov(10), EstadoRegisto.VALIDADO, "8")), List.of(), List.of());

        assertThat(r.horasSubmetidas()).isEqualByComparingTo("8");
    }

    @Test
    void tarefasContagens() {
        Tarefa atrasada = tarefa(EstadoTarefa.ABERTA, nov(10), null, 0);
        Tarefa emDia = tarefa(EstadoTarefa.ABERTA, nov(12), null, 0);
        Tarefa noPrazo = tarefa(EstadoTarefa.CONCLUIDA, nov(5), true, 2);
        Tarefa tarde = tarefa(EstadoTarefa.CONCLUIDA, nov(5), false, 1);
        Tarefa cancelada = tarefa(EstadoTarefa.CANCELADA, nov(5), null, 0);

        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29), List.of(), List.of(),
                List.of(atrasada, emDia, noPrazo, tarde, cancelada));

        assertThat(r.tarefas().atribuidas()).isEqualTo(5);
        assertThat(r.tarefas().concluidas()).isEqualTo(2);
        assertThat(r.tarefas().concluidasNoPrazo()).isEqualTo(1);
        assertThat(r.tarefas().canceladas()).isEqualTo(1);
        assertThat(r.tarefas().abertasAtrasadas()).isEqualTo(1);
        assertThat(r.tarefas().reaberturas()).isEqualTo(3);
    }

    private static Tarefa tarefa(EstadoTarefa estado, LocalDate prevista, Boolean noPrazo, int reaberturas) {
        Tarefa t = new Tarefa();
        t.setEstado(estado);
        t.setDataPrevista(prevista);
        t.setNoPrazo(noPrazo);
        t.setReaberturas(reaberturas);
        return t;
    }
}
