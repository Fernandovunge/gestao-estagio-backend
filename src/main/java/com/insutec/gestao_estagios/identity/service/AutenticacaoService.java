package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.shared.seguranca.PoliticaSenha;

import com.insutec.gestao_estagios.config.JwtProperties;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.identity.dto.LoginRequest;
import com.insutec.gestao_estagios.identity.dto.LoginResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.repository.RedefinicaoSenhaRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import com.insutec.gestao_estagios.seguranca.bloqueio.AcessoSuspenso;
import com.insutec.gestao_estagios.seguranca.bloqueio.ProtecaoLogin;
import com.insutec.gestao_estagios.seguranca.bloqueio.Suspensao;
import com.insutec.gestao_estagios.shared.exception.CredenciasIncorretas;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Locale;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
public class AutenticacaoService {

    /** Sem estado: a regra da senha forte (spec 2026-11-20). */
    private final PoliticaSenha politica = new PoliticaSenha();

    private static final String CREDENCIAIS_INVALIDAS = "Credencias inválidas ou conta indisponivel";

    /** Papéis com senha de pelo menos senhaMinimaGestao caracteres. */
    private static final Set<String> PAPEIS_GESTAO = Set.of("ADMIN", "INSTITUICAO");

    private final UsuarioRepository usuarioRepository;
    private final EstudanteRepository estudanteRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RedefinicaoSenhaRepository redefinicoes;
    private final JwtProperties propriedades;
    private final ProtecaoLogin protecaoLogin;
    private final RegistoAcessosService registoAcessos;
    private final SegurancaProperties seguranca;
    /** Leituras curtas, fechadas antes da verificação da senha (ver autenticar). */
    private final TransactionTemplate leitura;

    /**
     * Hash de uma senha que ninguém conhece. Quando o identificador não
     * existe, a senha é verificada contra ele: a resposta demora o mesmo e
     * não revela que contas existem.
     */
    private final String hashFalso;

    public AutenticacaoService(
            UsuarioRepository usuarioRepository,
            EstudanteRepository estudanteRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties propriedades,
            ProtecaoLogin protecaoLogin,
            RegistoAcessosService registoAcessos,
            SegurancaProperties seguranca,
            PlatformTransactionManager transacoes,
            RedefinicaoSenhaRepository redefinicoes
    ){
        this.redefinicoes = redefinicoes;
        this.usuarioRepository = usuarioRepository;
        this.estudanteRepository = estudanteRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.propriedades = propriedades;
        this.protecaoLogin = protecaoLogin;
        this.registoAcessos = registoAcessos;
        this.seguranca = seguranca;
        this.leitura = new TransactionTemplate(transacoes);
        this.leitura.setReadOnly(true);
        this.hashFalso = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Login por número de estudante ou email. Falhas seguidas no mesmo
     * identificador bloqueiam-no (ver ProtecaoLogin); todas as tentativas
     * ficam no registo de acessos.
     *
     * Sem transação de propósito: a verificação da senha (BCrypt) é lenta, e
     * segurar uma ligação da base durante ela, mais outra para gravar a falha,
     * esgotaria o pool com poucos logins simultâneos. A conta é lida numa
     * transação curta e cada escrita tem a sua.
     */
    public LoginResponse autenticar(LoginRequest request){
        String identificador = request.identificador().trim();
        String chave = identificador.toLowerCase(Locale.ROOT);

        Optional<Suspensao> suspensao = protecaoLogin.suspensao(chave);
        if (suspensao.isPresent()) {
            registoAcessos.registar(EventoAcesso.LOGIN_BLOQUEADO, null, chave);
            throw new AcessoSuspenso(suspensao.get());
        }

        Optional<Usuario> encontrado = ler(() -> estudanteRepository
                .findByNumeroEstudanteIgnoreCase(identificador)
                .map(Estudante::getUsuario)
                .or(() -> usuarioRepository.findByEmail(chave)));

        if (encontrado.isEmpty()) {
            passwordEncoder.matches(request.senha(), hashFalso);
            throw falha(EventoAcesso.LOGIN_IDENTIFICADOR_DESCONHECIDO, null, chave);
        }

        Usuario usuario = encontrado.get();

        // A senha é verificada antes do estado da conta, para uma conta
        // inativa não responder mais depressa.
        if (!passwordEncoder.matches(request.senha(), usuario.getHashSenha())) {
            throw falha(EventoAcesso.LOGIN_SENHA_ERRADA, usuario.getId(), chave);
        }

        if (!Boolean.TRUE.equals(usuario.getContaAtiva()) || !Boolean.TRUE.equals(usuario.getContaNaoBloqueada())) {
            registoAcessos.registar(EventoAcesso.LOGIN_CONTA_INDISPONIVEL, usuario.getId(), chave);
            throw credenciaisInvalidas();
        }

        protecaoLogin.limpar(chave);

        // Senhas antigas de contas de gestão, mais curtas que a regra atual.
        if (ehGestao(usuario) && tamanho(request.senha()) < seguranca.getSenhaMinimaGestao()
                && !Boolean.TRUE.equals(usuario.getAlteracaoSenhaObrigatoria())) {
            usuarioRepository.exigirTrocaDeSenha(usuario.getId());
            usuario.setAlteracaoSenhaObrigatoria(true);
        }

        registoAcessos.registar(EventoAcesso.LOGIN_SUCESSO, usuario.getId(), chave);

        return new LoginResponse(
                jwtService.gerarToken(usuario),
                "Bearer",
                propriedades.getExpiracao(),
                Boolean.TRUE.equals(usuario.getAlteracaoSenhaObrigatoria()),
                papeis(usuario)
        );
    }

    /** Sem transação, pelo mesmo motivo do login. */
    public LoginResponse alterarSenha(Long id, String senhaAtual, String novaSenha){
        Usuario usuario = ler(() -> usuarioRepository.findById(id))
                .orElseThrow(() -> new RecursoNaoEncontradoException("A conta de utilizador não foi encontrada"));

        if(!Boolean.TRUE.equals(usuario.getContaAtiva()) || !Boolean.TRUE.equals(usuario.getContaNaoBloqueada())){
            throw new RegraNegocioException("A conta não está disponivel para está operação.");
        }

        if(!passwordEncoder.matches(senhaAtual, usuario.getHashSenha())){
            registoAcessos.registar(EventoAcesso.SENHA_ALTERACAO_FALHADA, usuario.getId(), usuario.getEmail());
            throw  new RegraNegocioException("A senha atual está incorreta.");
        }
        politica.exigir(novaSenha, ehGestao(usuario) ? seguranca.getSenhaMinimaGestao() : PoliticaSenha.MINIMO,
                usuario.getNomeCompleto(), usuario.getEmail());
        if (passwordEncoder.matches(novaSenha, usuario.getHashSenha())){
            throw new RegraNegocioException("A nova senha deve ser diferente da senha atual.");
        }

        usuarioRepository.atualizarSenha(usuario.getId(), passwordEncoder.encode(novaSenha));
        usuario.setAlteracaoSenhaObrigatoria(false);
        // Links de redefinição ainda por usar deixam de valer: a pessoa já escolheu a senha.
        redefinicoes.anularPendentes(usuario.getId(), Instant.now());
        registoAcessos.registar(EventoAcesso.SENHA_ALTERADA, usuario.getId(), usuario.getEmail());

        return new LoginResponse(
                jwtService.gerarToken(usuario),
                "Bearer",
                propriedades.getExpiracao(),
                false,
                papeis(usuario));
    }

    /** Lê a conta numa transação curta, já com os papéis carregados. */
    private Optional<Usuario> ler(Supplier<Optional<Usuario>> consulta) {
        Optional<Usuario> usuario = leitura.execute(estado -> {
            Optional<Usuario> resultado = consulta.get();
            resultado.ifPresent(u -> Hibernate.initialize(u.getPapeis()));
            return resultado;
        });
        return usuario == null ? Optional.empty() : usuario;
    }

    /**
     * Conta a falha e regista-a. Se esta falha bloquear, regista também o bloqueio e a resposta já diz até
     * quando (429); senão, a resposta de sempre (401).
     */
    private RuntimeException falha(EventoAcesso evento, Long usuarioId, String chave) {
        Optional<Suspensao> suspensao = protecaoLogin.registarFalha(chave);
        registoAcessos.registar(evento, usuarioId, chave);
        if (suspensao.isPresent()) {
            registoAcessos.registar(EventoAcesso.BLOQUEIO_ATIVADO, usuarioId, chave);
            return new AcessoSuspenso(suspensao.get());
        }
        return credenciaisInvalidas();
    }

    private static boolean ehGestao(Usuario usuario) {
        return usuario.getPapeis().stream().anyMatch(p -> PAPEIS_GESTAO.contains(p.getNome()));
    }

    private static int tamanho(String senha) {
        return senha.codePointCount(0, senha.length());
    }

    private static Set<String> papeis(Usuario usuario) {
        return usuario.getPapeis().stream()
                .map(papel -> papel.getNome())
                .collect(Collectors.toSet());
    }

    private static CredenciasIncorretas credenciaisInvalidas() {
        return new CredenciasIncorretas(HttpStatus.UNAUTHORIZED, CREDENCIAIS_INVALIDAS);
    }
}
