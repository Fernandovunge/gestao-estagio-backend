package com.insutec.gestao_estagios.seguranca.acessos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RegistoAcessosServiceTest {

    private static final Instant AGORA = Instant.parse("2026-10-29T10:00:00Z");

    @Mock private RegistoAcessoRepository repositorio;

    private RegistoAcessosService servico;

    @BeforeEach
    void preparar() {
        servico = new RegistoAcessosService(repositorio, Clock.fixed(AGORA, ZoneOffset.UTC));
        MockHttpServletRequest pedido = new MockHttpServletRequest();
        pedido.setRemoteAddr("10.0.0.7");
        pedido.addHeader("User-Agent", "x".repeat(400));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(pedido));
    }

    @AfterEach
    void limpar() {
        RequestContextHolder.resetRequestAttributes();
    }

    private RegistoAcesso guardado() {
        ArgumentCaptor<RegistoAcesso> captor = ArgumentCaptor.forClass(RegistoAcesso.class);
        verify(repositorio).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void registaComIpENavegadorDoPedido() {
        servico.registar(EventoAcesso.LOGIN_SUCESSO, 3L, "coord@insutec.ao");

        RegistoAcesso r = guardado();
        assertThat(r.getEvento()).isEqualTo(EventoAcesso.LOGIN_SUCESSO);
        assertThat(r.getUsuarioId()).isEqualTo(3L);
        assertThat(r.getIdentificador()).isEqualTo("coord@insutec.ao");
        assertThat(r.getIp()).isEqualTo("10.0.0.7");
        assertThat(r.getUserAgent()).hasSize(300);
        assertThat(r.getCriadoEm()).isEqualTo(AGORA);
    }

    @Test
    void registaSemPedidoAtivo() {
        RequestContextHolder.resetRequestAttributes();

        servico.registar(EventoAcesso.SENHA_REPOSTA, 3L, "sistema");

        RegistoAcesso r = guardado();
        assertThat(r.getIp()).isNull();
        assertThat(r.getUserAgent()).isNull();
    }

    @Test
    void identificadorLongoECortado() {
        servico.registar(EventoAcesso.LOGIN_IDENTIFICADOR_DESCONHECIDO, null, "a".repeat(300));

        assertThat(guardado().getIdentificador()).hasSize(254);
    }
}
