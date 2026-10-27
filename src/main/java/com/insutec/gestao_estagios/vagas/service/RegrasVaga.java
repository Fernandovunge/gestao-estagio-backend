package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;

import java.time.LocalDate;
import java.time.ZoneId;

/** Regras partilhadas sobre vagas. */
public final class RegrasVaga {

    public static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    private RegrasVaga() {
    }

    public static LocalDate hoje() {
        return LocalDate.now(LUANDA);
    }

    /** Aberta a candidaturas: publicada, de empresa ativa e aprovada, dentro do prazo. */
    public static boolean aberta(Vaga vaga, LocalDate hoje) {
        return vaga.getEstado() == EstadoVaga.PUBLICADA
                && Boolean.TRUE.equals(vaga.getEmpresa().getContaAtiva())
                && vaga.getEmpresa().getEstadoAprovacao() == EstadoAprovacaoEmpresa.APROVADA
                && !vaga.getDataLimiteCandidatura().isBefore(hoje);
    }
}
