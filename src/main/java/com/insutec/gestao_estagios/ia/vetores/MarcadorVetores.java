package com.insutec.gestao_estagios.ia.vetores;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Marca vetores para recalcular, na transação de quem alterou os dados. */
@Component
public class MarcadorVetores {

    private final RepositorioVetores repositorio;
    private final ApplicationEventPublisher publicador;

    public MarcadorVetores(RepositorioVetores repositorio, ApplicationEventPublisher publicador) {
        this.repositorio = repositorio;
        this.publicador = publicador;
    }

    public void estudante(long id) {
        repositorio.marcarPendente(TipoVetor.ESTUDANTE, id);
        // Quem alterou o perfil está à espera: calcula-se logo depois de gravar (CalculoImediato).
        publicador.publishEvent(new PerfilMarcado(id));
    }

    public void vaga(long id) {
        repositorio.marcarPendente(TipoVetor.VAGA, id);
        repositorio.marcarPendente(TipoVetor.VAGA_AREA, id);
    }

    public void interesses(long estudanteId) {
        repositorio.marcarPendente(TipoVetor.INTERESSES, estudanteId);
        publicador.publishEvent(new PerfilMarcado(estudanteId));
    }

    public void curso(long id) {
        repositorio.marcarPendente(TipoVetor.CURSO, id);
    }
}
