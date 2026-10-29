package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContaServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PapelRepository papelRepository;
    @Mock private EstudanteRepository estudanteRepository;
    @Mock private InstituicaoRepository instituicaoRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ProtecaoLogin protecaoLogin;
    @Mock private RegistoAcessosService registoAcessos;

    private ContaService contaService;
    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Instituicao outra = instituicao(2, "OUTRA");

    @BeforeEach
    void preparar() {
        contaService = new ContaService(
                usuarioRepository, papelRepository, estudanteRepository,
                instituicaoRepository, passwordEncoder,
                new GeradorSenhaTemporaria(), new UsuarioAtual(usuarioRepository),
                protecaoLogin, registoAcessos);

        lenient().when(passwordEncoder.encode(anyString()))
                .thenAnswer(inv -> "hash:" + inv.getArgument(0));
        lenient().when(usuarioRepository.save(any(Usuario.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void limparContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void reporSenhaLimpaBloqueioERegista() {
        guardarNoRepositorio(usuario(1, "admin@x.ao", "ADMIN"));
        guardarNoRepositorio(usuario(5, "aluno@x.ao", "ESTUDANTE"));
        SecurityContextHolder.getContext().setAuthentication(autenticacao(1, "ADMIN"));

        contaService.reporSenha(5L, autenticacao(1, "ADMIN"));

        verify(protecaoLogin).limparConta(5L);
        verify(registoAcessos).registarNaTransacaoAtual(EventoAcesso.SENHA_REPOSTA, 5L, "admin@x.ao");
    }

    @Test
    void reporSenhaSemAutorRegistaSistema() {
        Usuario alvo = usuario(5, "aluno@x.ao", "ESTUDANTE");

        contaService.gerarNovaSenha(alvo);

        verify(registoAcessos).registarNaTransacaoAtual(EventoAcesso.SENHA_REPOSTA, 5L, "sistema");
    }

    private Usuario guardarNoRepositorio(Usuario usuario) {
        lenient().when(usuarioRepository.findById(usuario.getId()))
                .thenReturn(Optional.of(usuario));
        return usuario;
    }

    @Test
    void criarContaNormalizaEmailECodificaSenha() {
        when(papelRepository.findByNome("ORIENTADOR"))
                .thenReturn(Optional.of(papel("ORIENTADOR")));

        ContaService.ContaCriada criada = contaService.criarConta(
                new ContaService.NovaConta(
                        " Ana Costa ", " Docente@INSUTEC.ao ", "ORIENTADOR", insutec));

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(guardado.capture());
        Usuario usuario = guardado.getValue();

        assertThat(usuario.getEmail()).isEqualTo("docente@insutec.ao");
        assertThat(usuario.getNomeCompleto()).isEqualTo("Ana Costa");
        assertThat(usuario.getAlteracaoSenhaObrigatoria()).isTrue();
        assertThat(usuario.getInstituicao()).isSameAs(insutec);
        assertThat(usuario.getPapeis()).extracting("nome").containsExactly("ORIENTADOR");
        assertThat(criada.senhaTemporaria()).hasSize(12);
        assertThat(usuario.getHashSenha()).isEqualTo("hash:" + criada.senhaTemporaria());
    }

    @Test
    void criarContaComEmailExistenteLancaDuplicado() {
        when(usuarioRepository.existsByEmail("docente@insutec.ao")).thenReturn(true);

        assertThatThrownBy(() -> contaService.criarConta(new ContaService.NovaConta(
                "Ana", "DOCENTE@insutec.ao", "ORIENTADOR", insutec)))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessage("Já existe uma conta associada a este email.");
    }

    @Test
    void adminRepoeSenhaDeEstudante() {
        guardarNoRepositorio(usuario(1, "admin@x.ao", "ADMIN"));
        Usuario alvo = guardarNoRepositorio(usuario(5, "aluno@x.ao", "ESTUDANTE"));
        alvo.setAlteracaoSenhaObrigatoria(false);

        String senha = contaService.reporSenha(5L, autenticacao(1, "ADMIN"));

        assertThat(senha).hasSize(12);
        assertThat(alvo.getHashSenha()).isEqualTo("hash:" + senha);
        assertThat(alvo.getAlteracaoSenhaObrigatoria()).isTrue();
    }

    @Test
    void adminNaoRepoeSenhaDeOutroAdmin() {
        guardarNoRepositorio(usuario(1, "admin@x.ao", "ADMIN"));
        guardarNoRepositorio(usuario(2, "admin2@x.ao", "ADMIN"));

        assertThatThrownBy(() -> contaService.reporSenha(2L, autenticacao(1, "ADMIN")))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void instituicaoRepoeSenhaDeOrientadorDaSuaInstituicao() {
        Usuario coordenacao = guardarNoRepositorio(usuario(3, "coord@x.ao", "INSTITUICAO"));
        coordenacao.setInstituicao(insutec);
        Usuario orientador = guardarNoRepositorio(usuario(6, "doc@x.ao", "ORIENTADOR"));
        orientador.setInstituicao(insutec);

        String senha = contaService.reporSenha(6L, autenticacao(3, "INSTITUICAO"));

        assertThat(orientador.getHashSenha()).isEqualTo("hash:" + senha);
    }

    @Test
    void instituicaoNaoRepoeSenhaDeInstituicao() {
        Usuario coordenacao = guardarNoRepositorio(usuario(3, "coord@x.ao", "INSTITUICAO"));
        coordenacao.setInstituicao(insutec);
        Usuario colega = guardarNoRepositorio(usuario(4, "coord2@x.ao", "INSTITUICAO"));
        colega.setInstituicao(insutec);

        assertThatThrownBy(() -> contaService.reporSenha(4L, autenticacao(3, "INSTITUICAO")))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void instituicaoNaoRepoeSenhaDeOutraInstituicao() {
        Usuario coordenacao = guardarNoRepositorio(usuario(3, "coord@x.ao", "INSTITUICAO"));
        coordenacao.setInstituicao(insutec);
        Usuario orientador = guardarNoRepositorio(usuario(6, "doc@x.ao", "ORIENTADOR"));
        orientador.setInstituicao(outra);

        assertThatThrownBy(() -> contaService.reporSenha(6L, autenticacao(3, "INSTITUICAO")))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void alvoInexistenteLancaNaoEncontrado() {
        guardarNoRepositorio(usuario(1, "admin@x.ao", "ADMIN"));
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> contaService.reporSenha(99L, autenticacao(1, "ADMIN")))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void instituicaoDoAutorAdminEhInsutec() {
        guardarNoRepositorio(usuario(1, "admin@x.ao", "ADMIN"));
        when(instituicaoRepository.findBySiglaIgnoreCase("INSUTEC"))
                .thenReturn(Optional.of(insutec));

        assertThat(contaService.instituicaoDoAutor(autenticacao(1, "ADMIN")))
                .isSameAs(insutec);
    }
}
