package com.insutec.gestao_estagios.falhas;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** O controller só liga o pedido ao serviço; regras (404/409) em FalhasServiceIntegracaoTest, HTTP no e2e. */
class FalhaControllerTest {

    private final FalhasService servico = mock(FalhasService.class);
    private final FalhaController controller = new FalhaController(servico);

    @Test
    void soOAdminEntra() {
        assertThat(FalhaController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void listaAbertasOuResolvidas() {
        when(servico.listar(true)).thenReturn(List.of());

        assertThat(controller.listar(true)).isEmpty();
        controller.listar(false);

        verify(servico).listar(true);
        verify(servico).listar(false);
    }

    @Test
    void resolverUsaOIdDoAdminAutenticadoEDevolve204() {
        var autor = new UsernamePasswordAuthenticationToken("42", null, List.of());

        var resposta = controller.resolver(7L, autor);

        verify(servico).resolver(7L, 42L);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}
