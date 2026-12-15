package com.insutec.gestao_estagios.seguranca.limite;

import com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class FiltroLimitePedidosTest {

    @Mock private RegistoAcessosService registoAcessos;

    private FiltroLimitePedidos filtro() {
        return new FiltroLimitePedidos(
                new LimitadorPorIp(Clock.fixed(Instant.parse("2026-10-29T10:00:00Z"), ZoneOffset.UTC), 1),
                registoAcessos, new JsonMapper());
    }

    private static MockHttpServletRequest pedido(String metodo, String caminho) {
        MockHttpServletRequest pedido = new MockHttpServletRequest(metodo, caminho);
        pedido.setRemoteAddr("10.0.0.7");
        pedido.addHeader("User-Agent", "teste");
        return pedido;
    }

    private static MockHttpServletResponse executar(FiltroLimitePedidos filtro, MockHttpServletRequest pedido,
                                                    MockFilterChain cadeia) throws Exception {
        MockHttpServletResponse resposta = new MockHttpServletResponse();
        filtro.doFilter(pedido, resposta, cadeia);
        return resposta;
    }

    @Test
    void rotaForaDoLimiteNaoConta() throws Exception {
        FiltroLimitePedidos f = filtro();
        for (int i = 0; i < 3; i++) {
            MockFilterChain cadeia = new MockFilterChain();
            executar(f, pedido("GET", "/api/vagas"), cadeia);
            assertThat(cadeia.getRequest()).isNotNull();
        }
    }

    @Test
    void segundoLoginRecebe429ComRetryAfterEJson() throws Exception {
        FiltroLimitePedidos f = filtro();
        executar(f, pedido("POST", "/api/auth/login"), new MockFilterChain());

        MockFilterChain cadeia = new MockFilterChain();
        MockHttpServletResponse resposta = executar(f, pedido("POST", "/api/auth/login"), cadeia);

        assertThat(resposta.getStatus()).isEqualTo(429);
        assertThat(resposta.getHeader("Retry-After")).isEqualTo("60");
        assertThat(resposta.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .contains("Demasiadas tentativas. Tente novamente dentro de instantes.")
                .contains("\"mensagem\"")
                .contains("\"segundos\":60");
        assertThat(cadeia.getRequest()).isNull();
    }

    @Test
    void caminhoCodificadoContaComoOMesmo() throws Exception {
        FiltroLimitePedidos f = filtro();
        executar(f, pedido("POST", "/api/auth/login"), new MockFilterChain());

        MockHttpServletResponse resposta = executar(f, pedido("POST", "/api/auth/%6Cogin"), new MockFilterChain());

        assertThat(resposta.getStatus()).isEqualTo(429);
    }

    @Test
    void registaLimiteIpSoNaPrimeiraRecusa() throws Exception {
        FiltroLimitePedidos f = filtro();
        for (int i = 0; i < 3; i++) {
            executar(f, pedido("POST", "/api/auth/alterar-senha"), new MockFilterChain());
        }

        verify(registoAcessos, times(1)).registar(
                any(EventoAcesso.class), isNull(), isNull(), any(), any());
        verify(registoAcessos).registar(EventoAcesso.LIMITE_IP, null, null, "10.0.0.7", "teste");
    }
}
