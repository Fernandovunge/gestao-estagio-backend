package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.ResumoResponse;
import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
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
                                    List<DiaEspecial> especiais, List<Atividade> atividades) {
        return calcularInterrompido(inicio, fim, null, registos, especiais, atividades);
    }

    private ResumoResponse calcularInterrompido(LocalDate inicio, LocalDate fim, LocalDate interrompidoEm,
                                                List<RegistoDiario> registos, List<DiaEspecial> especiais,
                                                List<Atividade> atividades) {
        return ResumoEstagio.calcular(new ResumoEstagio.Dados(inicio, fim, interrompidoEm, SEG_SEX, new BigDecimal("40"), registos,
                especiais, atividades, 2), HOJE, AGORA, props);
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
    void atividadesContaPorEstado() {
        List<Atividade> atividades = List.of(
                atividade(EstadoAtividade.VALIDADA, nov(5)),
                atividade(EstadoAtividade.REJEITADA, nov(6)),
                atividade(EstadoAtividade.NAO_ENTREGUE, nov(9)),
                atividade(EstadoAtividade.POR_SUBMETER, nov(20)),
                atividade(EstadoAtividade.CANCELADA, nov(7)));

        ResumoResponse r = calcular(INICIO, nov(30), List.of(), List.of(), atividades);

        assertThat(r.atividades().total()).isEqualTo(4);
        assertThat(r.atividades().validadas()).isEqualTo(1);
        assertThat(r.atividades().rejeitadas()).isEqualTo(1);
        assertThat(r.atividades().naoEntregues()).isEqualTo(1);
        assertThat(r.atividades().porSubmeter()).isEqualTo(1);
        assertThat(r.atividades().submetidas()).isZero();
        assertThat(r.atividades().percentagemCumprida()).isEqualTo(33.3);
    }

    @Test
    void resumoContaEmExecucaoEmCorrecaoEProgresso() {
        Atividade execucao = atividade(EstadoAtividade.EM_EXECUCAO, nov(9));          // prazo passado: conta na base
        Atividade correcao = atividade(EstadoAtividade.EM_CORRECAO, nov(20));         // correção aberta: fora da base
        Atividade validada = atividade(EstadoAtividade.VALIDADA, nov(5));
        execucao.getTarefas().add(tarefa(true));
        execucao.getTarefas().add(tarefa(false));
        correcao.getTarefas().add(tarefa(true));

        ResumoResponse r = calcular(INICIO, nov(30), List.of(), List.of(), List.of(execucao, correcao, validada));

        assertThat(r.atividades().emExecucao()).isEqualTo(1);
        assertThat(r.atividades().emCorrecao()).isEqualTo(1);
        assertThat(r.atividades().rejeitadas()).isZero();
        assertThat(r.atividades().progressoTarefas().feitas()).isEqualTo(2);
        assertThat(r.atividades().progressoTarefas().total()).isEqualTo(3);
        assertThat(r.atividades().percentagemCumprida()).isEqualTo(50.0);
    }

    private static com.insutec.gestao_estagios.estagios.entity.AtividadeTarefa tarefa(boolean feita) {
        var t = new com.insutec.gestao_estagios.estagios.entity.AtividadeTarefa();
        t.setFeita(feita);
        return t;
    }

    @Test
    void atividadesSemBaseDaPercentagemNula() {
        ResumoResponse r = calcular(INICIO, nov(30), List.of(), List.of(),
                List.of(atividade(EstadoAtividade.POR_SUBMETER, nov(20))));

        assertThat(r.atividades().percentagemCumprida()).isNull();
    }

    private static Atividade atividade(EstadoAtividade estado, LocalDate prazo) {
        Atividade a = new Atividade();
        a.setEstado(estado);
        a.setPrazo(prazo);
        return a;
    }

    // ---- Fase 5A ----

    private static RegistoDiario marcado(LocalDate dia, com.insutec.gestao_estagios.estagios.entity.Aviso... avisos) {
        RegistoDiario r = registo(dia, EstadoRegisto.SUBMETIDO, "8");
        r.setEntradaEm(dia.atTime(8, 0).toInstant(java.time.ZoneOffset.ofHours(1)));
        r.setAvisos(avisos.length == 0
                ? java.util.EnumSet.noneOf(com.insutec.gestao_estagios.estagios.entity.Aviso.class)
                : java.util.EnumSet.copyOf(java.util.List.of(avisos)));
        return r;
    }

    @Test
    void pontualidadeChegadaContaSoDiasComEntrada() {
        var atraso = com.insutec.gestao_estagios.estagios.entity.Aviso.ATRASO;
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29),
                List.of(marcado(nov(2)), marcado(nov(3), atraso), marcado(nov(4)),
                        registo(nov(5), EstadoRegisto.SUBMETIDO, "8")), // registo tardio, sem entrada
                List.of(), List.of());

        assertThat(r.pontualidadeChegada()).isEqualTo(66.7);
    }

    @Test
    void semEntradasPontualidadeChegadaNull() {
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29),
                List.of(registo(nov(5), EstadoRegisto.SUBMETIDO, "8")), List.of(), List.of());
        assertThat(r.pontualidadeChegada()).isNull();
    }

    @Test
    void avisosContados() {
        var fora = com.insutec.gestao_estagios.estagios.entity.Aviso.FORA_DO_LOCAL;
        var atraso = com.insutec.gestao_estagios.estagios.entity.Aviso.ATRASO;
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29),
                List.of(marcado(nov(2), fora, atraso), marcado(nov(3), fora)), List.of(), List.of());

        assertThat(r.avisos()).containsEntry(fora, 2).containsEntry(atraso, 1)
                .containsEntry(com.insutec.gestao_estagios.estagios.entity.Aviso.SEM_MARCACAO, 0)
                .hasSize(com.insutec.gestao_estagios.estagios.entity.Aviso.values().length);
    }

    @Test
    void faltasEAbertosContados() {
        RegistoDiario aberto = registo(nov(11), EstadoRegisto.ABERTO, "1");
        aberto.setHoras(null);
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29),
                List.of(registo(nov(3), EstadoRegisto.FALTA, "8"), aberto), List.of(), List.of());

        assertThat(r.registos().faltas()).isEqualTo(1);
        assertThat(r.registos().abertos()).isEqualTo(1);
    }

    @Test
    void faltaContaLogoMesmoDentroDoPrazo() {
        // falta no dia 10 (hoje é 11): ainda dentro dos 3 dias, mas é falta já
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29),
                List.of(registo(nov(10), EstadoRegisto.FALTA, "8")), List.of(), List.of());

        assertThat(r.diasEmFalta()).isEqualTo(6); // 2–6 (prazo passado) + 10 (falta)
    }

    @Test
    void faltaNaoSomaHorasSubmetidas() {
        ResumoResponse r = calcular(INICIO, LocalDate.of(2027, 1, 29),
                List.of(registo(nov(10), EstadoRegisto.FALTA, "8"), registo(nov(9), EstadoRegisto.VALIDADO, "8")),
                List.of(), List.of());

        assertThat(r.horasSubmetidas()).isEqualByComparingTo("8");
    }
}
