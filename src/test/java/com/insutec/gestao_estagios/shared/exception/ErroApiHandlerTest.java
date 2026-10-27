package com.insutec.gestao_estagios.shared.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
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
}
