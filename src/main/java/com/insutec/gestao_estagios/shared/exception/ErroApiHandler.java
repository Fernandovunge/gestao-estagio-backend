package com.insutec.gestao_estagios.shared.exception;

import com.insutec.gestao_estagios.seguranca.bloqueio.AcessoSuspenso;
import org.springframework.http.HttpHeaders;
import com.insutec.gestao_estagios.vagas.dto.AlteracoesCriticasResponse;
import com.insutec.gestao_estagios.vagas.service.AlteracoesCriticasException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ErroApiHandler {

    private static final Logger log =
            LoggerFactory.getLogger(ErroApiHandler.class);

    @ExceptionHandler(AlteracoesCriticasException.class)
    public ResponseEntity<AlteracoesCriticasResponse> tratarAlteracoesCriticas(
            AlteracoesCriticasException excecao) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new AlteracoesCriticasResponse(
                excecao.getMessage(), excecao.getCamposCriticos(), excecao.getCandidatosAtivos()));
    }

    @ExceptionHandler(RecursoDuplicadoException.class)
    public ResponseEntity<MensagemErro> tratarRecursoDuplicado(
            RecursoDuplicadoException excecao) {
        return resposta(HttpStatus.CONFLICT, excecao.getMessage());
    }

    @ExceptionHandler({
            RecursoNaoEncontradoException.class,
            EntidadadeNaoEcontrada.class
    })
    public ResponseEntity<MensagemErro> tratarRecursoNaoEncontrado(
            RuntimeException excecao) {
        return resposta(HttpStatus.NOT_FOUND, excecao.getMessage());
    }

    @ExceptionHandler(RegraNegocioException.class)
    public ResponseEntity<MensagemErro> tratarRegraNegocio(
            RegraNegocioException excecao) {
        return resposta(HttpStatus.UNPROCESSABLE_ENTITY, excecao.getMessage());
    }

    @ExceptionHandler(AcessoNegadoException.class)
    public ResponseEntity<MensagemErro> tratarAcessoNegado(
            AcessoNegadoException excecao) {
        return resposta(HttpStatus.FORBIDDEN, excecao.getMessage());
    }

    // Lançada pelo @PreAuthorize quando o papel não é suficiente.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<MensagemErro> tratarSemPermissao(
            AccessDeniedException excecao) {
        return resposta(HttpStatus.FORBIDDEN,
                "Não tem permissão para executar esta operação.");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<MensagemErro> tratarRotaInexistente(NoResourceFoundException excecao) {
        return resposta(HttpStatus.NOT_FOUND, "Rota não encontrada.");
    }

    /** Demasiadas falhas no login: 429 com o tempo de espera (no cabeçalho e no corpo, que o browser lê sempre). */
    @ExceptionHandler(AcessoSuspenso.class)
    public ResponseEntity<MensagemEspera> tratarAcessoSuspenso(AcessoSuspenso excecao) {
        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(excecao.getSegundos()))
                .body(new MensagemEspera(excecao.getMessage(), excecao.getSegundos()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<MensagemErro> tratarResponseStatus(
            ResponseStatusException excecao) {
        return ResponseEntity
                .status(excecao.getStatusCode())
                .body(new MensagemErro(excecao.getReason()));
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

        return resposta(HttpStatus.BAD_REQUEST, mensagem);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class
    })
    public ResponseEntity<MensagemErro> tratarPedidoMalFormado(
            Exception excecao) {
        // Um campo que o pedido não tem (por exemplo um que deixou de existir) é recusado e dito pelo nome
        // (spec 2026-11-20): FAIL_ON_UNKNOWN_PROPERTIES está ligado em application.yaml.
        for (Throwable c = excecao; c != null; c = c.getCause()) {
            if (c instanceof tools.jackson.databind.exc.UnrecognizedPropertyException u) {
                return resposta(HttpStatus.BAD_REQUEST,
                        "O campo «" + u.getPropertyName() + "» não existe neste pedido.");
            }
        }
        return resposta(HttpStatus.BAD_REQUEST,
                "O pedido contém dados em falta ou num formato inválido.");
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<MensagemErro> tratarConflitoDeVersao(
            ObjectOptimisticLockingFailureException excecao) {
        return resposta(HttpStatus.CONFLICT,
                "Os dados foram alterados por outro pedido. Atualize e tente novamente.");
    }

    // Ex.: impasse (deadlock) na base quando o mesmo estudante confirma duas
    // ofertas ao mesmo tempo. Uma das operações é cancelada pela base.
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<MensagemErro> tratarConflitoDeBloqueio(
            PessimisticLockingFailureException excecao) {
        log.warn("Conflito de bloqueio na base de dados: {}", excecao.getMessage());
        return resposta(HttpStatus.CONFLICT,
                "O pedido entrou em conflito com outro feito ao mesmo tempo. Tente novamente.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<MensagemErro> tratarFicheiroGrande(
            MaxUploadSizeExceededException excecao) {
        // Limite do pedido HTTP (10 MB, para o relatório); CV e documentos têm 5 MB em ArmazenamentoFicheiros.
        return resposta(HttpStatus.CONTENT_TOO_LARGE, "O ficheiro excede o limite de 10 MB.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<MensagemErro> tratarIntegridade(
            DataIntegrityViolationException excecao) {

        log.warn("Ocorreu um conflito de integridade na base de dados.");

        return resposta(HttpStatus.CONFLICT,
                "Os dados entram em conflito com um registo existente.");
    }

    private ResponseEntity<MensagemErro> resposta(
            HttpStatus estado, String mensagem) {
        return ResponseEntity.status(estado).body(new MensagemErro(mensagem));
    }

    public record MensagemErro(String mensagem) {}

    /** Resposta 429: a mensagem e quantos segundos esperar. */
    public record MensagemEspera(String mensagem, long segundos) {}
}
