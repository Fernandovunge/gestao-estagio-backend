package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.shared.seguranca.PoliticaSenha;

import com.insutec.gestao_estagios.identity.dto.SenhaRepostaResponse;
import com.insutec.gestao_estagios.identity.entity.RedefinicaoSenha;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.RedefinicaoSenhaRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.service.EnvioEmail;
import com.insutec.gestao_estagios.notificacao.service.ModeloEmail;
import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import com.insutec.gestao_estagios.seguranca.bloqueio.ProtecaoLogin;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Repor a senha de um ADMIN: em vez de uma senha temporária (que quem repõe veria), o dono recebe
 * por email um link de uso único para definir a senha nova. A senha antiga vale até o link ser usado.
 */
@Service
public class RedefinicaoSenhaService {

    /** Sem estado: a regra da senha forte (spec 2026-11-20). */
    private final PoliticaSenha politica = new PoliticaSenha();

    static final Duration VALIDADE = Duration.ofHours(24);
    static final String LINK_INVALIDO = "Este link já não é válido. Peça outro a um administrador.";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final RedefinicaoSenhaRepository repositorio;
    private final UsuarioRepository usuarios;
    private final UsuarioAtual usuarioAtual;
    private final EnvioEmail envio;
    private final ModeloEmail modelo;
    private final PasswordEncoder codificador;
    private final ProtecaoLogin protecao;
    private final RegistoAcessosService registos;
    private final SegurancaProperties seguranca;
    private final Clock relogio;

    public RedefinicaoSenhaService(RedefinicaoSenhaRepository repositorio, UsuarioRepository usuarios,
                                   UsuarioAtual usuarioAtual, EnvioEmail envio, ModeloEmail modelo,
                                   PasswordEncoder codificador, ProtecaoLogin protecao, RegistoAcessosService registos,
                                   SegurancaProperties seguranca, Clock relogio) {
        this.repositorio = repositorio;
        this.usuarios = usuarios;
        this.usuarioAtual = usuarioAtual;
        this.envio = envio;
        this.modelo = modelo;
        this.codificador = codificador;
        this.protecao = protecao;
        this.registos = registos;
        this.seguranca = seguranca;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public boolean ehAdmin(Long usuarioId) {
        return usuarios.findById(usuarioId).map(RedefinicaoSenhaService::temPapelAdmin).orElse(false);
    }

    /**
     * Envia o link ao dono. Se o email falhar, a transação é desfeita: o link novo não fica
     * e os anteriores continuam válidos.
     */
    @Transactional
    public SenhaRepostaResponse pedir(Long alvoId, Authentication autor) {
        Usuario quem = usuarioAtual.usuario(autor);
        if (!temPapelAdmin(quem)) {
            throw new AcessoNegadoException("Não tem permissão para repor a senha desta conta.");
        }
        Usuario alvo = usuarios.findById(alvoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Utilizador não encontrado."));
        if (alvo.getId().equals(quem.getId())) {
            throw new RegraNegocioException("Use \"Alterar senha\" para a sua própria conta.");
        }
        if (!envio.ligado()) {
            throw new RegraNegocioException("O email não está ligado: não é possível enviar o link de redefinição.");
        }

        Instant agora = Instant.now(relogio);
        repositorio.anularPendentes(alvo.getId(), agora);
        String token = novoToken();
        RedefinicaoSenha r = new RedefinicaoSenha();
        r.setUsuario(alvo);
        r.setCriadoPor(quem);
        r.setTokenHash(hash(token));
        r.setCriadoEm(agora);
        r.setExpiraEm(agora.plus(VALIDADE));
        repositorio.save(r);

        String link = modelo.urlFrontend() + "/redefinir-senha?token=" + token;
        if (!envio.enviar(modelo.linkRedefinicao(alvo.getEmail(), alvo.getNomeCompleto(), link, r.getExpiraEm()))) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível enviar o email. Tente mais tarde.");
        }
        registos.registarNaTransacaoAtual(EventoAcesso.SENHA_REPOSTA, alvo.getId(), quem.getEmail());
        return new SenhaRepostaResponse(alvo.getId(), null, true);
    }

    @Transactional
    public void usar(String token, String novaSenha) {
        Instant agora = Instant.now(relogio);
        RedefinicaoSenha r = repositorio.findByTokenHash(hash(token))
                .filter(x -> x.valido(agora))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, LINK_INVALIDO));
        Usuario u = r.getUsuario();
        // Os links de redefinição são só para contas de gestão (ADMIN): mínimo de 12.
        politica.exigir(novaSenha, seguranca.getSenhaMinimaGestao(), u.getNomeCompleto(), u.getEmail());
        u.setHashSenha(codificador.encode(novaSenha));
        u.setAlteracaoSenhaObrigatoria(false);
        r.setUsadoEm(agora);
        protecao.limparConta(u.getId());
        registos.registarNaTransacaoAtual(EventoAcesso.SENHA_ALTERADA, u.getId(), u.getEmail());
    }

    static String hash(String token) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String novoToken() {
        byte[] b = new byte[32];
        ALEATORIO.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static boolean temPapelAdmin(Usuario u) {
        return u.getPapeis().stream().anyMatch(p -> "ADMIN".equals(p.getNome()));
    }
}
