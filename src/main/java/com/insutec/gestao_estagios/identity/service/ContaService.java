package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.PapelRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.instituicao.repository.InstituicaoRepository;
import com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import com.insutec.gestao_estagios.seguranca.bloqueio.ProtecaoLogin;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.GeradorSenhaTemporaria;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Criação de contas por outra pessoa (coordenação, admin, empresa) com
 * senha temporária, e reposição de senha.
 */
@Service
public class ContaService {

    /** Papéis cuja senha a coordenação (INSTITUICAO) pode repor. */
    private static final Set<String> GERIDOS_PELA_INSTITUICAO =
            Set.of("ESTUDANTE", "ORIENTADOR");

    public record NovaConta(
            String nomeCompleto,
            String email,
            String papel,
            Instituicao instituicao) {
    }

    public record ContaCriada(Usuario usuario, String senhaTemporaria) {
    }

    private final UsuarioRepository usuarioRepository;
    private final PapelRepository papelRepository;
    private final EstudanteRepository estudanteRepository;
    private final InstituicaoRepository instituicaoRepository;
    private final PasswordEncoder passwordEncoder;
    private final GeradorSenhaTemporaria geradorSenha;
    private final UsuarioAtual usuarioAtual;
    private final ProtecaoLogin protecaoLogin;
    private final RegistoAcessosService registoAcessos;

    public ContaService(
            UsuarioRepository usuarioRepository,
            PapelRepository papelRepository,
            EstudanteRepository estudanteRepository,
            InstituicaoRepository instituicaoRepository,
            PasswordEncoder passwordEncoder,
            GeradorSenhaTemporaria geradorSenha,
            UsuarioAtual usuarioAtual,
            ProtecaoLogin protecaoLogin,
            RegistoAcessosService registoAcessos) {
        this.usuarioRepository = usuarioRepository;
        this.papelRepository = papelRepository;
        this.estudanteRepository = estudanteRepository;
        this.instituicaoRepository = instituicaoRepository;
        this.passwordEncoder = passwordEncoder;
        this.geradorSenha = geradorSenha;
        this.usuarioAtual = usuarioAtual;
        this.protecaoLogin = protecaoLogin;
        this.registoAcessos = registoAcessos;
    }

    @Transactional
    public ContaCriada criarConta(NovaConta dados) {
        String email = normalizarEmail(dados.email());

        if (usuarioRepository.existsByEmail(email)) {
            throw new RecursoDuplicadoException(
                    "Já existe uma conta associada a este email.");
        }

        Papel papel = papelRepository.findByNome(dados.papel())
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "O papel " + dados.papel() + " não está configurado."));

        String senha = geradorSenha.gerar();

        Usuario usuario = new Usuario();
        usuario.setNomeCompleto(dados.nomeCompleto().trim());
        usuario.setEmail(email);
        usuario.setHashSenha(passwordEncoder.encode(senha));
        usuario.setContaAtiva(true);
        usuario.setContaNaoBloqueada(true);
        usuario.setAlteracaoSenhaObrigatoria(true);
        usuario.setInstituicao(dados.instituicao());
        usuario.setPapeis(new HashSet<>(List.of(papel)));

        return new ContaCriada(usuarioRepository.save(usuario), senha);
    }

    /**
     * Instituição em nome da qual o autor cria registos: a sua, se for
     * INSTITUICAO; o INSUTEC, se for ADMIN.
     */
    @Transactional(readOnly = true)
    public Instituicao instituicaoDoAutor(Authentication autor) {
        Usuario usuario = usuarioAtual.usuario(autor);

        if (usuario.getInstituicao() != null) {
            return usuario.getInstituicao();
        }

        // Sem instituição na conta (o admin): a do sistema, que é só uma. Não depende da sigla, que o admin pode mudar.
        return instituicaoRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "A instituição ainda não está registada."));
    }

    /**
     * Gera uma nova senha temporária, verificando se o autor pode fazê-lo:
     * ADMIN repõe qualquer conta que não seja ADMIN; INSTITUICAO repõe
     * estudantes e orientadores da sua instituição.
     */
    @Transactional
    public String reporSenha(Long alvoId, Authentication autor) {
        Usuario autorUsuario = usuarioAtual.usuario(autor);
        Usuario alvo = usuarioRepository.findById(alvoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Utilizador não encontrado."));

        if (!podeReporSenha(autorUsuario, alvo)) {
            throw new AcessoNegadoException(
                    "Não tem permissão para repor a senha desta conta.");
        }

        return gerarNovaSenha(alvo);
    }

    /** Sem verificação de permissões: quem chama já as verificou. */
    @Transactional
    public String gerarNovaSenha(Usuario alvo) {
        String senha = geradorSenha.gerar();
        alvo.setHashSenha(passwordEncoder.encode(senha));
        alvo.setAlteracaoSenhaObrigatoria(true);
        usuarioRepository.save(alvo);

        // A pessoa pode entrar logo, mesmo que estivesse bloqueada por falhas.
        protecaoLogin.limparConta(alvo.getId());
        registoAcessos.registarNaTransacaoAtual(EventoAcesso.SENHA_REPOSTA, alvo.getId(), emailDoAutor());
        return senha;
    }

    /** Email de quem está autenticado; "sistema" se ninguém estiver. */
    private String emailDoAutor() {
        Authentication autor = SecurityContextHolder.getContext().getAuthentication();
        if (autor == null || autor.getName() == null) {
            return "sistema";
        }
        try {
            return usuarioRepository.findById(Long.valueOf(autor.getName().trim()))
                    .map(Usuario::getEmail)
                    .orElse("sistema");
        } catch (NumberFormatException ex) {
            return "sistema";
        }
    }

    private boolean podeReporSenha(Usuario autor, Usuario alvo) {
        if (temPapel(alvo, "ADMIN")) {
            return false;
        }
        if (temPapel(autor, "ADMIN")) {
            return true;
        }
        if (!temPapel(autor, "INSTITUICAO")) {
            return false;
        }

        boolean papelGerido = alvo.getPapeis().stream()
                .anyMatch(p -> GERIDOS_PELA_INSTITUICAO.contains(p.getNome()));
        if (!papelGerido || autor.getInstituicao() == null) {
            return false;
        }

        Long instituicaoAlvo = instituicaoDe(alvo);
        return Objects.equals(autor.getInstituicao().getId(), instituicaoAlvo);
    }

    // Estudantes registados antes da Fase 1 só têm a instituição na
    // tabela estudante.
    private Long instituicaoDe(Usuario alvo) {
        if (alvo.getInstituicao() != null) {
            return alvo.getInstituicao().getId();
        }
        return estudanteRepository.findById(alvo.getId())
                .map(e -> e.getInstituicao() != null ? e.getInstituicao().getId() : null)
                .orElse(null);
    }

    private static boolean temPapel(Usuario usuario, String papel) {
        return usuario.getPapeis().stream().anyMatch(p -> papel.equals(p.getNome()));
    }

    private static String normalizarEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
