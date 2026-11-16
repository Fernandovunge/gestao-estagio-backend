package com.insutec.gestao_estagios.falhas;

import com.insutec.gestao_estagios.falhas.dto.FalhaResponse;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Regista as falhas das tarefas em segundo plano e avisa o ADMIN (sino + email, no máximo um aviso por tipo por hora).
 * O registo corre numa transação própria e nunca lança: quem falhou continua como antes.
 */
@Service
public class FalhasService {

    private static final Logger log = LoggerFactory.getLogger(FalhasService.class);

    static final Duration INTERVALO_AVISOS = Duration.ofHours(1);
    static final Duration JANELA_RESOLVIDAS = Duration.ofDays(30);
    private static final int MAX_MENSAGEM = 500;
    private static final int MAX_DESCRICAO = 200;
    private static final int MAX_AVISO = 300;
    private static final Pattern CONTROLO = Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]");

    private final FalhasRepositorio repositorio;
    private final NotificacaoRepository notificacoes;
    private final NotificacaoService notificacaoService;
    private final UsuarioRepository usuarios;
    private final TransactionTemplate transacaoPropria;
    private final Clock relogio;

    public FalhasService(FalhasRepositorio repositorio, NotificacaoRepository notificacoes,
                         NotificacaoService notificacaoService, UsuarioRepository usuarios,
                         PlatformTransactionManager transacoes, Clock relogio) {
        this.repositorio = repositorio;
        this.notificacoes = notificacoes;
        this.notificacaoService = notificacaoService;
        this.usuarios = usuarios;
        this.transacaoPropria = new TransactionTemplate(transacoes);
        this.transacaoPropria.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.relogio = relogio;
    }

    public void registar(TipoFalha tipo, String chave, String descricao, String mensagem) {
        try {
            String d = limpar(descricao, MAX_DESCRICAO);
            String m = limpar(mensagem, MAX_MENSAGEM);
            transacaoPropria.executeWithoutResult(s -> {
                Instant agora = Instant.now(relogio);
                if (repositorio.registar(tipo, chave, d, m, agora)) {
                    avisar(tipo, d, m, agora);
                }
            });
        } catch (RuntimeException ex) {
            log.error("Não foi possível registar a falha {} {}: {} (falha original: {})", tipo, chave, ex.getMessage(), mensagem);
        }
    }

    public void resolverAutomaticamente(TipoFalha tipo, String chave) {
        try {
            transacaoPropria.executeWithoutResult(s -> repositorio.resolverAberta(tipo, chave, Instant.now(relogio)));
        } catch (RuntimeException ex) {
            log.error("Não foi possível resolver a falha {} {}: {}", tipo, chave, ex.getMessage());
        }
    }

    public List<FalhaResponse> listar(boolean resolvidas) {
        return resolvidas ? repositorio.resolvidasDesde(Instant.now(relogio).minus(JANELA_RESOLVIDAS))
                : repositorio.abertas();
    }

    public void resolver(long id, long adminId) {
        if (repositorio.resolver(id, adminId, Instant.now(relogio)) == 1) {
            return;
        }
        if (!repositorio.existe(id)) {
            throw new RecursoNaoEncontradoException("Falha não encontrada.");
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta falha já foi resolvida.");
    }

    public long contarEmAberto() {
        return repositorio.contarAbertas();
    }

    public int apagarResolvidasAntesDe(Instant limite) {
        return repositorio.apagarResolvidasAntesDe(limite);
    }

    /** Um aviso por tipo por hora; as falhas de email só vão para o sino (o email falharia também). */
    private void avisar(TipoFalha tipo, String descricao, String mensagem, Instant agora) {
        String referencia = "falha:" + tipo.name();
        if (notificacoes.existsByTipoAndReferenciaAndCriadaEmAfter(TipoNotificacao.FALHA_SISTEMA, referencia,
                agora.minus(INTERVALO_AVISOS))) {
            return;
        }
        String texto = cortar(descricao + ": " + mensagem, MAX_AVISO);
        List<Aviso> avisos = usuarios.findByPapeis_NomeAndContaAtivaTrue("ADMIN").stream()
                .map(admin -> Aviso.de(admin.getId(), TipoNotificacao.FALHA_SISTEMA, "Falha no sistema", texto,
                        "/admin/servicos", referencia))
                .map(a -> tipo == TipoFalha.EMAIL ? a.semEmail() : a)
                .toList();
        notificacaoService.notificar(avisos, null);
    }

    private static String limpar(String texto, int maximo) {
        String t = texto == null || texto.isBlank() ? "(sem detalhe)" : CONTROLO.matcher(texto).replaceAll("").strip();
        return cortar(t, maximo);
    }

    private static String cortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }
}
