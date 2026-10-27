package com.insutec.gestao_estagios.config;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RotaInexistenteTest {

    private static HandlerMapping mapeamento(Object resultado) {
        return (HttpServletRequest pedido) -> {
            if (resultado instanceof Exception e) {
                throw e;
            }
            return (HandlerExecutionChain) resultado;
        };
    }

    @Test
    void semControllerParaARotaEhInexistente() {
        RotaInexistente matcher = new RotaInexistente(List.of(mapeamento(null)));

        assertThat(matcher.matches(new MockHttpServletRequest("GET", "/api/nao-existe"))).isTrue();
    }

    @Test
    void rotaComControllerNaoEhInexistente() {
        RotaInexistente matcher = new RotaInexistente(
                List.of(mapeamento(new HandlerExecutionChain(new Object()))));

        assertThat(matcher.matches(new MockHttpServletRequest("GET", "/api/me"))).isFalse();
    }

    @Test
    void rotaQueExisteComOutroMetodoNaoEhInexistente() {
        RotaInexistente matcher = new RotaInexistente(
                List.of(mapeamento(new HttpRequestMethodNotSupportedException("DELETE"))));

        assertThat(matcher.matches(new MockHttpServletRequest("DELETE", "/api/me"))).isFalse();
    }
}
