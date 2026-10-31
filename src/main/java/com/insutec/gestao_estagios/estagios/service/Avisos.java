package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Aviso;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.LocalEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.Set;

/**
 * Avisos de presença para o supervisor (spec da Fase 5, §3). Não bloqueiam
 * nada (D7). Classe pura.
 */
public final class Avisos {

    /** A precisão do GPS dá margem ao raio, até este máximo. */
    static final double MARGEM_MAXIMA_METROS = 100;

    private Avisos() {
    }

    public static Set<Aviso> daEntrada(Estagio e, RegistoDiario r, Instant entrada, Double lat, Double lon,
                                       Double precisao, int toleranciaMin) {
        Set<Aviso> avisos = local(e, r, lat, lon, precisao);
        LocalTime hora = horaLuanda(entrada);
        if (diaDeTrabalho(e, r) && r.getHoraEntradaPrevista() != null
                && hora.isAfter(r.getHoraEntradaPrevista().plusMinutes(toleranciaMin))) {
            avisos.add(Aviso.ATRASO);
        }
        return avisos;
    }

    public static Set<Aviso> daSaida(Estagio e, RegistoDiario r, Instant saida, Double lat, Double lon,
                                     Double precisao, int toleranciaMin) {
        Set<Aviso> avisos = local(e, r, lat, lon, precisao);
        avisos.addAll(saidaAntecipada(e, r, saida, toleranciaMin));
        return avisos;
    }

    public static Set<Aviso> saidaAntecipada(Estagio e, RegistoDiario r, Instant saida, int toleranciaMin) {
        LocalTime hora = horaLuanda(saida);
        if (diaDeTrabalho(e, r) && r.getHoraSaidaPrevista() != null
                && hora.isBefore(r.getHoraSaidaPrevista().minusMinutes(toleranciaMin))) {
            return EnumSet.of(Aviso.SAIDA_ANTECIPADA);
        }
        return EnumSet.noneOf(Aviso.class);
    }

    /** Distância ao local, ou null se o estágio não tem local ou o pedido não trouxe coordenadas. */
    public static Integer distancia(Estagio e, Double lat, Double lon) {
        LocalEstagio local = e.getLocal();
        if (local == null || local.latitude() == null || lat == null || lon == null) {
            return null;
        }
        return Geo.distanciaMetros(local.latitude(), local.longitude(), lat, lon);
    }

    private static Set<Aviso> local(Estagio e, RegistoDiario r, Double lat, Double lon, Double precisao) {
        Set<Aviso> avisos = EnumSet.noneOf(Aviso.class);
        if (!verificaLocal(e, r)) {
            return avisos;
        }
        if (lat == null || lon == null) {
            avisos.add(Aviso.SEM_LOCALIZACAO);
            return avisos;
        }
        double margem = Math.min(precisao == null ? 0 : precisao, MARGEM_MAXIMA_METROS);
        if (distancia(e, lat, lon) > e.getLocal().raioMetros() + margem) {
            avisos.add(Aviso.FORA_DO_LOCAL);
        }
        return avisos;
    }

    /** Dia presencial com local definido (estágios da Fase 4, sem modalidade, não são verificados). */
    private static boolean verificaLocal(Estagio e, RegistoDiario r) {
        if (e.getModalidade() == null || e.getLocal() == null) {
            return false;
        }
        DayOfWeek dia = r.getData().getDayOfWeek();
        return e.getModalidade() == Modalidade.PRESENCIAL
                || (e.getModalidade() == Modalidade.HIBRIDO && e.getDiasPresenciais().contains(dia));
    }

    private static boolean diaDeTrabalho(Estagio e, RegistoDiario r) {
        return e.getDiasTrabalho() != null && e.getDiasTrabalho().contains(r.getData().getDayOfWeek());
    }

    /** Hora de Luanda, ao minuto (08:15:59 conta como 08:15). */
    private static LocalTime horaLuanda(Instant instante) {
        return instante.atZone(RegrasVaga.LUANDA).toLocalTime().truncatedTo(ChronoUnit.MINUTES);
    }
}
