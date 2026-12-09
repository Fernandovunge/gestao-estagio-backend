package com.insutec.gestao_estagios.ia.vetores;

import org.springframework.stereotype.Component;

/** Marca vetores para recalcular, na transação de quem alterou os dados. */
@Component
public class MarcadorVetores {

    private final RepositorioVetores repositorio;

    public MarcadorVetores(RepositorioVetores repositorio) {
        this.repositorio = repositorio;
    }

    public void estudante(long id) {
        repositorio.marcarPendente(TipoVetor.ESTUDANTE, id);
    }

    public void vaga(long id) {
        repositorio.marcarPendente(TipoVetor.VAGA, id);
        repositorio.marcarPendente(TipoVetor.VAGA_AREA, id);
    }

    public void interesses(long estudanteId) {
        repositorio.marcarPendente(TipoVetor.INTERESSES, estudanteId);
    }

    public void curso(long id) {
        repositorio.marcarPendente(TipoVetor.CURSO, id);
    }
}
