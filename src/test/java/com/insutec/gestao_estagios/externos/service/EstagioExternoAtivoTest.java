package com.insutec.gestao_estagios.externos.service;

import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EstagioExternoAtivoTest {

    @Mock private PedidoEstagioExternoRepository repositorio;
    @InjectMocks private EstagioExternoAtivo ativo;

    @Test
    void comPedidoAtivoDa422() {
        when(repositorio.ativoDoEstudante(10L)).thenReturn(true);
        assertThatThrownBy(() -> ativo.exigirSemExterno(10L))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Tem um estágio externo em curso ou por aprovar.");
    }

    @Test
    void semPedidoPassa() {
        assertThatCode(() -> ativo.exigirSemExterno(10L)).doesNotThrowAnyException();
    }
}
