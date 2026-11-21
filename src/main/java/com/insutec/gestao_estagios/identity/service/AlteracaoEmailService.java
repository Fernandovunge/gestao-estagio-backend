package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.identity.dto.EmailPendenteResponse;
import com.insutec.gestao_estagios.identity.entity.AlteracaoEmail;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.AlteracaoEmailRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.EnvioEmail;
import com.insutec.gestao_estagios.notificacao.service.ModeloEmail;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * O email de entrada só muda por confirmação com link enviado ao email novo (decisão do utilizador, spec 2026-11-21).
 * Até lá a conta continua a entrar com o antigo, que recebe um aviso do pedido.
 */
@Service
public class AlteracaoEmailService implements AlteracaoEmailConsulta {

    static final Duration VALIDADE = Duration.ofHours(24);
    static final String LINK_INVALIDO = "Este link já não é válido. Peça a quem gere a sua conta que o envie de novo.";
    static final String EM_USO = "Este email já está em uso.";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final AlteracaoEmailRepository repositorio;
    private final UsuarioRepository usuarios;
    private final EmpresaRepository empresas;
    private final UsuarioAtual usuarioAtual;
    private final GestaoDaConta gestao;
    private final EnvioEmail envio;
    private final ModeloEmail modelo;
    private final NotificacaoService notificacoes;
    private final Clock relogio;

    public AlteracaoEmailService(AlteracaoEmailRepository repositorio, UsuarioRepository usuarios, EmpresaRepository empresas,
                                 UsuarioAtual usuarioAtual, GestaoDaConta gestao, EnvioEmail envio, ModeloEmail modelo,
                                 NotificacaoService notificacoes, Clock relogio) {
        this.repositorio = repositorio;
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.usuarioAtual = usuarioAtual;
        this.gestao = gestao;
        this.envio = envio;
        this.modelo = modelo;
        this.notificacoes = notificacoes;
        this.relogio = relogio;
    }

    /** Envia o link ao email novo e o aviso ao antigo; um envio falhado desfaz o pedido. */
    @Transactional
    public EmailPendenteResponse pedir(Long usuarioId, String emailNovo, Authentication autor) {
        Usuario alvo = gerida(usuarioId, autor);
        String email = emailNovo.trim().toLowerCase(Locale.ROOT);
        if (email.equalsIgnoreCase(alvo.getEmail())) {
            throw new RegraNegocioException("É o email atual da conta.");
        }
        Instant agora = Instant.now(relogio);
        if (usuarios.existsByEmailAndIdNot(email, alvo.getId()) || repositorio.pedidoPorOutro(email, alvo.getId(), agora)) {
            throw new RecursoDuplicadoException(EM_USO);
        }
        if (!envio.ligado()) {
            throw new RegraNegocioException("O email não está ligado: não é possível confirmar o novo email.");
        }
        Usuario quem = usuarioAtual.usuario(autor);
        anularPendentes(alvo.getId(), agora);
        String token = novoToken();
        AlteracaoEmail a = new AlteracaoEmail();
        a.setUsuario(alvo);
        a.setEmailNovo(email);
        a.setTokenHash(RedefinicaoSenhaService.hash(token));
        a.setPedidoPor(quem);
        a.setCriadoEm(agora);
        a.setExpiraEm(agora.plus(VALIDADE));
        repositorio.save(a);

        String link = modelo.urlFrontend() + "/confirmar-email?token=" + token;
        boolean enviado = envio.enviar(modelo.linkConfirmacaoEmail(email, alvo.getNomeCompleto(), link, a.getExpiraEm()))
                && envio.enviar(modelo.avisoAlteracaoEmail(alvo.getEmail(), alvo.getNomeCompleto(), mascarar(email),
                quem.getNomeCompleto()));
        if (!enviado) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível enviar o email. Tente mais tarde.");
        }
        return new EmailPendenteResponse(email, agora, quem.getNomeCompleto(), a.getExpiraEm());
    }

    @Transactional
    public void cancelar(Long usuarioId, Authentication autor) {
        Usuario alvo = gerida(usuarioId, autor);
        anularPendentes(alvo.getId(), Instant.now(relogio));
    }

    /** O link do email novo: muda o email de entrada (e o de contacto, se for o responsável de uma empresa). */
    @Transactional
    public void confirmar(String token) {
        Instant agora = Instant.now(relogio);
        AlteracaoEmail a = repositorio.findByTokenHash(RedefinicaoSenhaService.hash(token))
                .filter(x -> x.valido(agora))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, LINK_INVALIDO));
        Usuario u = a.getUsuario();
        if (usuarios.existsByEmailAndIdNot(a.getEmailNovo(), u.getId())) {
            throw new RecursoDuplicadoException(EM_USO);
        }
        String antigo = u.getEmail();
        u.setEmail(a.getEmailNovo());
        a.setConfirmadoEm(agora);
        empresas.findByUsuarioResponsavel_Id(u.getId())
                .filter(e -> e.getEmailContacto() == null || e.getEmailContacto().equalsIgnoreCase(antigo))
                .ifPresent(e -> e.setEmailContacto(a.getEmailNovo()));
        notificacoes.notificar(List.of(Aviso.de(u.getId(), TipoNotificacao.EMAIL_ALTERADO, "Email alterado",
                "O email da sua conta passou a " + a.getEmailNovo() + ".", null, "email:" + a.getId())), null);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> pendente(Long usuarioId) {
        return repositorio.pendente(usuarioId, Instant.now(relogio)).map(AlteracaoEmail::getEmailNovo);
    }

    /** Um pedido novo, ou o cancelamento, anula os anteriores (entidade a entidade: sem limpar a sessão). */
    private void anularPendentes(Long usuarioId, Instant agora) {
        repositorio.findByUsuario_IdAndConfirmadoEmIsNullAndAnuladoEmIsNull(usuarioId).forEach(a -> a.setAnuladoEm(agora));
    }

    private Usuario gerida(Long usuarioId, Authentication autor) {
        return usuarios.findById(usuarioId)
                .filter(alvo -> gestao.podeGerir(alvo, autor))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
    }

    /** "n…@dominio" para o aviso ao email antigo. */
    static String mascarar(String email) {
        int arroba = email.indexOf('@');
        return arroba <= 0 ? email : email.charAt(0) + "…" + email.substring(arroba);
    }

    private static String novoToken() {
        byte[] b = new byte[32];
        ALEATORIO.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
