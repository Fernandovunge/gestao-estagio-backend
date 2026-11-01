package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Aviso;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.EnumSet;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static org.assertj.core.api.Assertions.assertThat;

class AvisosTest {

    // Local: (-8.8147, 13.2302), raio 300; horário 08:00–17:00; seg–sex; PRESENCIAL.
    private static final double LAT = -8.8147, LON = 13.2302;
    /** Graus de latitude por metro (aprox.). */
    private static final double GRAU_POR_METRO = 1 / 110_574.0;
    private static final LocalDate TERCA = LocalDate.of(2026, 11, 10);

    private final Estagio estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));

    private RegistoDiario registo(LocalDate dia) {
        RegistoDiario r = new RegistoDiario();
        r.setData(dia);
        r.setHoraEntradaPrevista(estagio.getHoraEntrada());
        r.setHoraSaidaPrevista(estagio.getHoraSaida());
        return r;
    }

    /** Hora de Luanda (UTC+1) no dia indicado. */
    private static Instant luanda(LocalDate dia, String hora) {
        return dia.atTime(LocalTime.parse(hora)).atZone(java.time.ZoneId.of("Africa/Luanda")).toInstant();
    }

    private java.util.Set<Aviso> entrada(String hora, Double lat, Double lon, Double precisao) {
        return Avisos.daEntrada(estagio, registo(TERCA), luanda(TERCA, hora), lat, lon, precisao, 15);
    }

    @Test
    void atrasoSoDepoisDaTolerancia() {
        assertThat(entrada("08:15", LAT, LON, null)).doesNotContain(Aviso.ATRASO);
        assertThat(entrada("08:15:59", LAT, LON, null)).doesNotContain(Aviso.ATRASO);
        assertThat(entrada("08:16", LAT, LON, null)).contains(Aviso.ATRASO);
    }

    @Test
    void foraDoLocalComMargemDePrecisao() {
        double a350 = LAT - 350 * GRAU_POR_METRO;
        double a450 = LAT - 450 * GRAU_POR_METRO;
        assertThat(entrada("08:00", a350, LON, 60.0)).doesNotContain(Aviso.FORA_DO_LOCAL);
        assertThat(entrada("08:00", a350, LON, 5000.0)).doesNotContain(Aviso.FORA_DO_LOCAL);
        assertThat(entrada("08:00", a350, LON, null)).contains(Aviso.FORA_DO_LOCAL);
        assertThat(entrada("08:00", a450, LON, 5000.0)).contains(Aviso.FORA_DO_LOCAL);
    }

    @Test
    void semLocalizacaoNumDiaPresencial() {
        assertThat(entrada("08:00", null, null, null)).containsExactly(Aviso.SEM_LOCALIZACAO);
    }

    @Test
    void remotoNuncaVerificaLocal() {
        estagio.setModalidade(Modalidade.REMOTO);
        assertThat(entrada("08:00", null, null, null)).isEmpty();
        assertThat(entrada("08:00", 0.0, 0.0, null)).isEmpty();
    }

    @Test
    void hibridoDiaNaoPresencialNaoVerificaLocal() {
        estagio.setModalidade(Modalidade.HIBRIDO);
        estagio.setDiasPresenciais(EnumSet.of(DayOfWeek.MONDAY));
        assertThat(entrada("08:00", null, null, null)).isEmpty();
    }

    @Test
    void estagioFase4SemHorarioSemAvisos() {
        estagio.setModalidade(null);
        estagio.setLocal(null);
        RegistoDiario r = new RegistoDiario();
        r.setData(TERCA);
        assertThat(Avisos.daEntrada(estagio, r, luanda(TERCA, "11:00"), null, null, null, 15)).isEmpty();
        assertThat(Avisos.daSaida(estagio, r, luanda(TERCA, "12:00"), null, null, null, 15)).isEmpty();
    }

    @Test
    void saidaAntecipada() {
        assertThat(Avisos.daSaida(estagio, registo(TERCA), luanda(TERCA, "16:45"), LAT, LON, null, 15))
                .doesNotContain(Aviso.SAIDA_ANTECIPADA);
        assertThat(Avisos.daSaida(estagio, registo(TERCA), luanda(TERCA, "16:44"), LAT, LON, null, 15))
                .contains(Aviso.SAIDA_ANTECIPADA);
    }

    @Test
    void diaForaDosDiasDeTrabalhoSemAvisosDeHorario() {
        LocalDate sabado = LocalDate.of(2026, 11, 7);
        assertThat(Avisos.daEntrada(estagio, registo(sabado), luanda(sabado, "11:00"), LAT, LON, null, 15))
                .doesNotContain(Aviso.ATRASO);
    }
}
