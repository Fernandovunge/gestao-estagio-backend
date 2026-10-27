
package com.insutec.gestao_estagios.shared.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ErroApiHandler {

    private static final Logger log =
            LoggerFactory.getLogger(ErroApiHandler.class);

    @ExceptionHandler(RecursoDuplicadoException.class)
    public ResponseEntity<MensagemErro> tratarRecursoDuplicado(
            RecursoDuplicadoException excecao) {

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(new MensagemErro(excecao.getMessage()));
    }

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    public ResponseEntity<MensagemErro> tratarRecursoNaoEncontrado(
            RecursoNaoEncontradoException excecao) {

        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(new MensagemErro(excecao.getMessage()));
    }

    @ExceptionHandler(RegraNegocioException.class)
    public ResponseEntity<MensagemErro> tratarRegraNegocio(
            RegraNegocioException excecao) {

        return ResponseEntity
                .status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new MensagemErro(excecao.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<MensagemErro> tratarValidacao(
            MethodArgumentNotValidException excecao) {

        String mensagem = excecao.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(erro -> erro.getDefaultMessage())
                .orElse("Os dados enviados são inválidos.");

        return ResponseEntity
                .badRequest()
                .body(new MensagemErro(mensagem));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<MensagemErro> tratarIntegridade(
            DataIntegrityViolationException excecao) {

        log.warn("Ocorreu um conflito de integridade na base de dados.");

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(new MensagemErro(
                        "Os dados entram em conflito com um registo existente."
                ));
    }

    public record MensagemErro(String mensagem) {}
}
