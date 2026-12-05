package com.insutec.gestao_estagios.candidaturas.entity;

import java.util.EnumSet;
import java.util.Set;

/** Estados da candidatura e transições permitidas (spec da Fase 2, secção 1). */
public enum EstadoCandidatura {
    SUBMETIDA, EM_ENTREVISTA, APROVADA, CONFIRMADA,
    NAO_SELECIONADA, REPROVADA, RECUSADA, DESISTIU, EXPIRADA, RETIRADA, ENCERRADA;

    public static final Set<EstadoCandidatura> ATIVOS = EnumSet.of(SUBMETIDA, EM_ENTREVISTA, APROVADA);

    /** Ocupam um lugar da vaga: a oferta por responder e a confirmada. */
    public static final Set<EstadoCandidatura> OCUPAM_LUGAR = EnumSet.of(APROVADA, CONFIRMADA);

    public boolean ativa() {
        return ATIVOS.contains(this);
    }

    public boolean podeIrPara(EstadoCandidatura destino) {
        return switch (this) {
            case SUBMETIDA -> EnumSet.of(EM_ENTREVISTA, NAO_SELECIONADA, DESISTIU, RETIRADA, ENCERRADA)
                    .contains(destino);
            case EM_ENTREVISTA -> EnumSet.of(APROVADA, REPROVADA, DESISTIU, RETIRADA, ENCERRADA)
                    .contains(destino);
            case APROVADA -> EnumSet.of(CONFIRMADA, RECUSADA, EXPIRADA, RETIRADA, ENCERRADA)
                    .contains(destino);
            default -> false;
        };
    }
}
