package com.insutec.gestao_estagios.vagas.service;

import lombok.Getter;

import java.util.List;

/** Alterações críticas numa vaga publicada com candidaturas ativas, sem confirmação (409). */
@Getter
public class AlteracoesCriticasException extends RuntimeException {

    private final List<String> camposCriticos;
    private final long candidatosAtivos;

    public AlteracoesCriticasException(List<String> camposCriticos, long candidatosAtivos) {
        super("Estas alterações vão ser comunicadas aos candidatos ativos.");
        this.camposCriticos = List.copyOf(camposCriticos);
        this.candidatosAtivos = candidatosAtivos;
    }
}
