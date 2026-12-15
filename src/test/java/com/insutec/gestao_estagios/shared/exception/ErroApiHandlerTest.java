package com.insutec.gestao_estagios.shared.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;

class ErroApiHandlerTest {

    @Test
    void conflitoDeVersaoDa409ComMensagemClara() {
        var resposta = new ErroApiHandler().tratarConflitoDeVersao(
                new ObjectOptimisticLockingFailureException("DocumentoEstudante", 1L));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resposta.getBody().mensagem())
                .isEqualTo("Os dados foram alterados por outro pedido. Atualize e tente novamente.");
    }

    @Test
    void conflitoDeBloqueioNaBaseDa409EmVezDe500() {
        var resposta = new ErroApiHandler().tratarConflitoDeBloqueio(
                new CannotAcquireLockException("deadlock detected"));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resposta.getBody().mensagem())
                .isEqualTo("O pedido entrou em conflito com outro feito ao mesmo tempo. Tente novamente.");
    }

    @Test
    void campoDesconhecidoDa400ComONomeDoCampo() {
        var json = tools.jackson.databind.json.JsonMapper.builder()
                .enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
        Exception causa = org.assertj.core.api.Assertions.catchException(
                () -> json.readValue("{\"nome\":\"Web\",\"descricao\":\"x\"}", Pedido.class));
        var resposta = new ErroApiHandler().tratarPedidoMalFormado(
                new org.springframework.http.converter.HttpMessageNotReadableException("JSON", causa,
                        new org.springframework.mock.http.MockHttpInputMessage(new byte[0])));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(resposta.getBody().mensagem()).isEqualTo("O campo «descricao» não existe neste pedido.");
    }

    @Test
    void outroPedidoMalFormadoMantemAMensagemGeral() {
        var resposta = new ErroApiHandler().tratarPedidoMalFormado(
                new org.springframework.http.converter.HttpMessageNotReadableException("JSON",
                        new org.springframework.mock.http.MockHttpInputMessage(new byte[0])));

        assertThat(resposta.getBody().mensagem()).isEqualTo("O pedido contém dados em falta ou num formato inválido.");
    }

    record Pedido(String nome) {
    }

    @Test
    void acessoSuspensoDa429ComRetryAfterEOsSegundos() {
        var resposta = new ErroApiHandler().tratarAcessoSuspenso(new com.insutec.gestao_estagios.seguranca.bloqueio.AcessoSuspenso(
                new com.insutec.gestao_estagios.seguranca.bloqueio.Suspensao(java.time.Instant.parse("2026-12-15T04:03:00Z"), 840)));

        org.assertj.core.api.Assertions.assertThat(resposta.getStatusCode().value()).isEqualTo(429);
        org.assertj.core.api.Assertions.assertThat(resposta.getHeaders().getFirst("Retry-After")).isEqualTo("840");
        org.assertj.core.api.Assertions.assertThat(resposta.getBody()).isEqualTo(new ErroApiHandler.MensagemEspera(
                "Demasiadas tentativas falhadas. Por segurança, só pode tentar de novo às 05:03.", 840));
    }
}
