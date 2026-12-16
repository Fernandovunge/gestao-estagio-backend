package com.insutec.gestao_estagios.ia.vetores;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class MarcadorVetoresTest {

    private final RepositorioVetores repositorio = mock(RepositorioVetores.class);
    private final ApplicationEventPublisher publicador = mock(ApplicationEventPublisher.class);
    private final MarcadorVetores marcador = new MarcadorVetores(repositorio, publicador);

    @Test
    void vagaMarcaVagaEArea() {
        marcador.vaga(7L);
        verify(repositorio).marcarPendente(TipoVetor.VAGA, 7L);
        verify(repositorio).marcarPendente(TipoVetor.VAGA_AREA, 7L);
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void estudanteECurso() {
        marcador.estudante(5L);
        marcador.curso(2L);
        verify(repositorio).marcarPendente(TipoVetor.ESTUDANTE, 5L);
        verify(repositorio).marcarPendente(TipoVetor.CURSO, 2L);
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void soOPerfilDoEstudantePedeOCalculoImediato() {
        marcador.estudante(5L);
        marcador.interesses(5L);
        marcador.vaga(7L);
        marcador.curso(2L);
        verify(publicador, times(2)).publishEvent(new PerfilMarcado(5L));
        verifyNoMoreInteractions(publicador);
    }
}
