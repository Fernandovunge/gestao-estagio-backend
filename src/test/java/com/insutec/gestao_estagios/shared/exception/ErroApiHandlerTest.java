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
}
