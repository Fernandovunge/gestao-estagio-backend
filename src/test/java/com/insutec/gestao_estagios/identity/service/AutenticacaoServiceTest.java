package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.config.JwtProperties;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.dto.LoginRequest;
import com.insutec.gestao_estagios.identity.dto.LoginResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import com.insutec.gestao_estagios.seguranca.bloqueio.ProtecaoLogin;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.seguranca.bloqueio.AcessoSuspenso;
import com.insutec.gestao_estagios.seguranca.bloqueio.Suspensao;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import com.insutec.gestao_estagios.identity.repository.RedefinicaoSenhaRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AutenticacaoServiceTest {

    private static final String MENSAGEM_401 = "Credencias inválidas ou conta indisponivel";

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private EstudanteRepository estudanteRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    @Mock private JwtProperties propriedades;
    @Mock private ProtecaoLogin protecaoLogin;
    @Mock private RegistoAcessosService registoAcessos;
    @Mock private PlatformTransactionManager transacoes;
    @Mock private RedefinicaoSenhaRepository redefinicoes;

    private AutenticacaoService autenticacaoService;

    @BeforeEach
    void preparar() {
        when(passwordEncoder.encode(anyString())).thenReturn("hash-falso");
        autenticacaoService = new AutenticacaoService(
                usuarioRepository, estudanteRepository, passwordEncoder, jwtService,
                propriedades, protecaoLogin, registoAcessos, new SegurancaProperties(), transacoes, redefinicoes);
        lenient().when(jwtService.gerarToken(any())).thenReturn("token");
    }

    private Usuario usuarioAtivo() {
        Usuario usuario = new Usuario();
        usuario.setId(1L);
        usuario.setEmail("aluno@insutec.ao");
        usuario.setHashSenha("hash");
        return usuario;
    }

    /** Conta encontrada pelo email, sem ser estudante. */
    private Usuario porEmail(Usuario usuario) {
        lenient().when(estudanteRepository.findByNumeroEstudanteIgnoreCase(anyString()))
                .thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail(usuario.getEmail())).thenReturn(Optional.of(usuario));
        return usuario;
    }

    private void falha401(LoginRequest pedido) {
        assertThatThrownBy(() -> autenticacaoService.autenticar(pedido))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> {
                    ResponseStatusException r = (ResponseStatusException) e;
                    assertThat(r.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(r.getReason()).isEqualTo(MENSAGEM_401);
                });
    }

    @Test
    void loginPorNumeroDeEstudanteComLetrasMaiusculas() {
        Usuario usuario = usuarioAtivo();
        Estudante estudante = new Estudante(usuario, "INF2024A01");

        when(estudanteRepository.findByNumeroEstudanteIgnoreCase("INF2024A01"))
                .thenReturn(Optional.of(estudante));
        when(passwordEncoder.matches("senha", "hash")).thenReturn(true);

        LoginResponse resposta = autenticacaoService.autenticar(
                new LoginRequest("  INF2024A01 ", "senha"));

        assertThat(resposta.token()).isEqualTo("token");
        verify(protecaoLogin).limpar("inf2024a01");
    }

    @Test
    void loginPorEmailNormalizaParaMinusculas() {
        Usuario usuario = usuarioAtivo();

        when(estudanteRepository.findByNumeroEstudanteIgnoreCase("Aluno@INSUTEC.ao"))
                .thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("aluno@insutec.ao"))
                .thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("senha", "hash")).thenReturn(true);

        autenticacaoService.autenticar(
                new LoginRequest("Aluno@INSUTEC.ao", "senha"));

        verify(usuarioRepository).findByEmail("aluno@insutec.ao");
    }

    @Test
    void identificadorBloqueadoNaoVerificaSenhaEDizAteQuando() {
        when(protecaoLogin.suspensao("coord@insutec.ao"))
                .thenReturn(Optional.of(new Suspensao(Instant.parse("2026-12-15T04:03:00Z"), 840)));

        assertThatThrownBy(() -> autenticacaoService.autenticar(new LoginRequest("Coord@insutec.ao", "SenhaCerta#2026")))
                .isInstanceOfSatisfying(AcessoSuspenso.class, e -> {
                    assertThat(e.getSegundos()).isEqualTo(840);
                    assertThat(e.getMessage()).isEqualTo(
                            "Demasiadas tentativas falhadas. Por segurança, só pode tentar de novo às 05:03.");
                });

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(registoAcessos).registar(EventoAcesso.LOGIN_BLOQUEADO, null, "coord@insutec.ao");
    }

    @Test
    void identificadorDesconhecidoVerificaHashFalsoEContaFalha() {
        when(estudanteRepository.findByNumeroEstudanteIgnoreCase("ninguem@x.ao"))
                .thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("ninguem@x.ao")).thenReturn(Optional.empty());

        falha401(new LoginRequest("ninguem@x.ao", "qualquer"));

        verify(passwordEncoder).matches("qualquer", "hash-falso");
        verify(protecaoLogin).registarFalha("ninguem@x.ao");
        verify(registoAcessos).registar(
                EventoAcesso.LOGIN_IDENTIFICADOR_DESCONHECIDO, null, "ninguem@x.ao");
    }

    @Test
    void senhaErradaContaFalhaERegistaBloqueioQuandoAtiva() {
        porEmail(usuarioAtivo());
        when(passwordEncoder.matches("errada", "hash")).thenReturn(false);
        when(protecaoLogin.registarFalha("aluno@insutec.ao"))
                .thenReturn(Optional.of(new Suspensao(Instant.parse("2026-12-15T04:03:00Z"), 900)));

        // A falha que ativa o bloqueio já diz até quando: a pessoa não fica a tentar às cegas.
        assertThatThrownBy(() -> autenticacaoService.autenticar(new LoginRequest("aluno@insutec.ao", "errada")))
                .isInstanceOfSatisfying(AcessoSuspenso.class, e -> assertThat(e.getSegundos()).isEqualTo(900));

        InOrder ordem = inOrder(registoAcessos);
        ordem.verify(registoAcessos).registar(EventoAcesso.LOGIN_SENHA_ERRADA, 1L, "aluno@insutec.ao");
        ordem.verify(registoAcessos).registar(EventoAcesso.BLOQUEIO_ATIVADO, 1L, "aluno@insutec.ao");
    }

    @Test
    void contaInativaComSenhaCertaNaoContaFalha() {
        Usuario usuario = porEmail(usuarioAtivo());
        usuario.setContaAtiva(false);
        when(passwordEncoder.matches("senha", "hash")).thenReturn(true);

        falha401(new LoginRequest("aluno@insutec.ao", "senha"));

        verify(protecaoLogin, never()).registarFalha(anyString());
        verify(registoAcessos).registar(EventoAcesso.LOGIN_CONTA_INDISPONIVEL, 1L, "aluno@insutec.ao");
    }

    @Test
    void contaInativaComSenhaErradaContaFalha() {
        Usuario usuario = porEmail(usuarioAtivo());
        usuario.setContaAtiva(false);
        when(passwordEncoder.matches("errada", "hash")).thenReturn(false);

        falha401(new LoginRequest("aluno@insutec.ao", "errada"));

        verify(protecaoLogin).registarFalha("aluno@insutec.ao");
    }

    @Test
    void loginCertoLimpaContador() {
        porEmail(usuarioAtivo());
        when(passwordEncoder.matches("senha", "hash")).thenReturn(true);

        autenticacaoService.autenticar(new LoginRequest("aluno@insutec.ao", "senha"));

        verify(protecaoLogin).limpar("aluno@insutec.ao");
        verify(registoAcessos).registar(EventoAcesso.LOGIN_SUCESSO, 1L, "aluno@insutec.ao");
    }

    @Test
    void adminComSenhaCurtaFicaObrigadoATrocar() {
        porEmail(usuario(7L, "admin@insutec.ao", "ADMIN"));
        when(passwordEncoder.matches("Curta#2026", "hash-antigo")).thenReturn(true);

        LoginResponse resposta = autenticacaoService.autenticar(
                new LoginRequest("admin@insutec.ao", "Curta#2026"));

        assertThat(resposta.alteracaoSenhaObrigatoria()).isTrue();
        verify(usuarioRepository).exigirTrocaDeSenha(7L);
    }

    @Test
    void estudanteComSenhaCurtaNaoEObrigado() {
        porEmail(usuario(8L, "est@insutec.ao", "ESTUDANTE"));
        when(passwordEncoder.matches("Curta#2026", "hash-antigo")).thenReturn(true);

        LoginResponse resposta = autenticacaoService.autenticar(
                new LoginRequest("est@insutec.ao", "Curta#2026"));

        assertThat(resposta.alteracaoSenhaObrigatoria()).isFalse();
        verify(usuarioRepository, never()).exigirTrocaDeSenha(any());
    }

    @Test
    void trocaParaSenhaCurtaRecusadaParaInstituicao() {
        Usuario coord = usuario(9L, "coord@insutec.ao", "INSTITUICAO");
        when(usuarioRepository.findById(9L)).thenReturn(Optional.of(coord));
        when(passwordEncoder.matches("Atual#2026abc", "hash-antigo")).thenReturn(true);
        lenient().when(passwordEncoder.matches("Curta#2026", "hash-antigo")).thenReturn(false);

        assertThatThrownBy(() -> autenticacaoService.alterarSenha(9L, "Atual#2026abc", "Curta#2026"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A senha deve ter entre 12 e 72 caracteres.");
        verify(usuarioRepository, never()).atualizarSenha(any(), any());
    }

    @Test
    void trocaParaSenhaCurtaAceiteParaEstudante() {
        Usuario est = usuario(10L, "est@insutec.ao", "ESTUDANTE");
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(est));
        when(passwordEncoder.matches("Atual#2026", "hash-antigo")).thenReturn(true);
        when(passwordEncoder.matches("Curta#2026", "hash-antigo")).thenReturn(false);

        autenticacaoService.alterarSenha(10L, "Atual#2026", "Curta#2026");

        verify(usuarioRepository).atualizarSenha(10L, "hash-falso");
        verify(registoAcessos).registar(EventoAcesso.SENHA_ALTERADA, 10L, "est@insutec.ao");
    }

    @Test
    void trocarASenhaAnulaOsLinksDeRedefinicaoPendentes() {
        Usuario est = usuario(10L, "est@insutec.ao", "ESTUDANTE");
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(est));
        when(passwordEncoder.matches("Atual#2026", "hash-antigo")).thenReturn(true);
        when(passwordEncoder.matches("Curta#2026", "hash-antigo")).thenReturn(false);

        autenticacaoService.alterarSenha(10L, "Atual#2026", "Curta#2026");

        // Um link enviado antes (por exemplo para um email comprometido) deixa de valer.
        verify(redefinicoes).anularPendentes(org.mockito.ArgumentMatchers.eq(10L), any());
    }

    @Test
    void senhaAtualErradaRegistaFalhaDeAlteracao() {
        Usuario est = usuario(10L, "est@insutec.ao", "ESTUDANTE");
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(est));
        when(passwordEncoder.matches("errada", "hash-antigo")).thenReturn(false);

        assertThatThrownBy(() -> autenticacaoService.alterarSenha(10L, "errada", "NovaSenha#2026"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A senha atual está incorreta.");
        verify(registoAcessos).registar(EventoAcesso.SENHA_ALTERACAO_FALHADA, 10L, "est@insutec.ao");
    }

    @Test
    void trocaRecusaSenhaComRepeticoesESemMudarNada() {
        Usuario est = usuario(10L, "est@insutec.ao", "ESTUDANTE");
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(est));
        when(passwordEncoder.matches("Atual#2026", "hash-antigo")).thenReturn(true);

        assertThatThrownBy(() -> autenticacaoService.alterarSenha(10L, "Atual#2026", "aaaaaaaaA1#x"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A senha não pode ter sequências nem repetições (por exemplo 1234, abcd, aaaa).");
        verify(usuarioRepository, never()).atualizarSenha(any(), any());
    }

    @Test
    void trocaRecusaSenhaComONome() {
        Usuario est = usuario(10L, "joaquim.sapalo@insutec.ao", "ESTUDANTE");
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(est));
        when(passwordEncoder.matches("Atual#2026", "hash-antigo")).thenReturn(true);

        assertThatThrownBy(() -> autenticacaoService.alterarSenha(10L, "Atual#2026", "Sapalo#2027x"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A senha não pode conter o seu nome nem o seu email.");
    }
}
