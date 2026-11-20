package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.identity.dto.SenhaRepostaResponse;
import com.insutec.gestao_estagios.identity.entity.RedefinicaoSenha;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.RedefinicaoSenhaRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.service.Email;
import com.insutec.gestao_estagios.notificacao.service.EnvioEmail;
import com.insutec.gestao_estagios.notificacao.service.ModeloEmail;
import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import com.insutec.gestao_estagios.seguranca.bloqueio.ProtecaoLogin;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RedefinicaoSenhaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-11-04T10:00:00Z");

    private final RedefinicaoSenhaRepository repositorio = mock(RedefinicaoSenhaRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final EnvioEmail envio = mock(EnvioEmail.class);
    private final PasswordEncoder codificador = mock(PasswordEncoder.class);
    private final ProtecaoLogin protecao = mock(ProtecaoLogin.class);
    private final RegistoAcessosService registos = mock(RegistoAcessosService.class);
    private RedefinicaoSenhaService servico;

    private final Authentication admin1 = autenticacao(1, "ADMIN");
    private Usuario autor;
    private Usuario alvo;

    @BeforeEach
    void preparar() {
        servico = new RedefinicaoSenhaService(repositorio, usuarios, new UsuarioAtual(usuarios), envio,
                new ModeloEmail("http://localhost:4200"), codificador, protecao, registos, new SegurancaProperties(),
                Clock.fixed(AGORA, ZoneOffset.UTC));
        autor = usuario(1, "admin1@insutec.ao", "ADMIN");
        alvo = usuario(2, "admin2@insutec.ao", "ADMIN");
        alvo.setHashSenha("hash-antigo");
        when(usuarios.findById(1L)).thenReturn(Optional.of(autor));
        when(usuarios.findById(2L)).thenReturn(Optional.of(alvo));
        when(envio.ligado()).thenReturn(true);
        when(envio.enviar(any())).thenReturn(true);
        when(repositorio.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private RedefinicaoSenha gravada() {
        ArgumentCaptor<RedefinicaoSenha> c = ArgumentCaptor.forClass(RedefinicaoSenha.class);
        verify(repositorio).save(c.capture());
        return c.getValue();
    }

    private String tokenDoEmail() {
        ArgumentCaptor<Email> e = ArgumentCaptor.forClass(Email.class);
        verify(envio).enviar(e.capture());
        String texto = e.getValue().texto();
        return texto.substring(texto.indexOf("token=") + 6).split("\\s")[0];
    }

    @Test
    void pedirSemEmailDa422() {
        when(envio.ligado()).thenReturn(false);

        assertThatThrownBy(() -> servico.pedir(2L, admin1)).isInstanceOf(RegraNegocioException.class)
                .hasMessage("O email não está ligado: não é possível enviar o link de redefinição.");
        verify(repositorio, never()).save(any());
    }

    @Test
    void pedirParaOProprioDa422() {
        assertThatThrownBy(() -> servico.pedir(1L, admin1)).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Use \"Alterar senha\" para a sua própria conta.");
    }

    @Test
    void coordenacaoNaoRepoeAdmin() {
        Usuario coord = usuario(5, "coord@insutec.ao", "INSTITUICAO");
        when(usuarios.findById(5L)).thenReturn(Optional.of(coord));

        assertThatThrownBy(() -> servico.pedir(2L, autenticacao(5, "INSTITUICAO")))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void pedirGuardaSoOHashEEnviaOLinkAoAlvo() {
        servico.pedir(2L, admin1);

        RedefinicaoSenha r = gravada();
        String token = tokenDoEmail();
        assertThat(r.getTokenHash()).hasSize(64).matches("[0-9a-f]{64}").isNotEqualTo(token);
        assertThat(r.getTokenHash()).isEqualTo(RedefinicaoSenhaService.hash(token));
        assertThat(r.getExpiraEm()).isEqualTo(AGORA.plus(Duration.ofHours(24)));
        assertThat(r.getUsuario()).isSameAs(alvo);
        assertThat(r.getCriadoPor()).isSameAs(autor);
        ArgumentCaptor<Email> e = ArgumentCaptor.forClass(Email.class);
        verify(envio).enviar(e.capture());
        assertThat(e.getValue().para()).isEqualTo("admin2@insutec.ao");
        assertThat(e.getValue().texto()).contains("http://localhost:4200/redefinir-senha?token=");
    }

    @Test
    void pedirAnulaOsAnteriores() {
        servico.pedir(2L, admin1);

        verify(repositorio).anularPendentes(2L, AGORA);
    }

    @Test
    void pedirComFalhaDoEmailDa502() {
        when(envio.enviar(any())).thenReturn(false);

        assertThatThrownBy(() -> servico.pedir(2L, admin1)).isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> {
                    assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(((ResponseStatusException) ex).getReason()).isEqualTo("Não foi possível enviar o email. Tente mais tarde.");
                });
    }

    @Test
    void pedirNaoMudaASenhaAntigaERegista() {
        SenhaRepostaResponse r = servico.pedir(2L, admin1);

        assertThat(alvo.getHashSenha()).isEqualTo("hash-antigo");
        assertThat(r.senhaTemporaria()).isNull();
        assertThat(r.credenciaisEnviadas()).isTrue();
        verify(registos).registarNaTransacaoAtual(EventoAcesso.SENHA_REPOSTA, 2L, "admin1@insutec.ao");
        verify(codificador, never()).encode(anyString());
    }

    private RedefinicaoSenha existente(String token) {
        RedefinicaoSenha r = new RedefinicaoSenha();
        r.setUsuario(alvo);
        r.setTokenHash(RedefinicaoSenhaService.hash(token));
        r.setCriadoEm(AGORA.minus(Duration.ofHours(1)));
        r.setExpiraEm(AGORA.plus(Duration.ofHours(23)));
        when(repositorio.findByTokenHash(RedefinicaoSenhaService.hash(token))).thenReturn(Optional.of(r));
        return r;
    }

    private void invalido(String token, String senha) {
        assertThatThrownBy(() -> servico.usar(token, senha)).isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> {
                    assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(((ResponseStatusException) ex).getReason())
                            .isEqualTo("Este link já não é válido. Peça outro a um administrador.");
                });
    }

    @Test
    void usarComTokenValidoDefineASenha() {
        RedefinicaoSenha r = existente("abc");
        when(codificador.encode("NovaSenhaForte#26")).thenReturn("hash-novo");
        alvo.setAlteracaoSenhaObrigatoria(true);

        servico.usar("abc", "NovaSenhaForte#26");

        assertThat(alvo.getHashSenha()).isEqualTo("hash-novo");
        assertThat(alvo.getAlteracaoSenhaObrigatoria()).isFalse();
        assertThat(r.getUsadoEm()).isEqualTo(AGORA);
        verify(protecao).limparConta(2L);
        verify(registos).registarNaTransacaoAtual(EventoAcesso.SENHA_ALTERADA, 2L, "admin2@insutec.ao");
    }

    @Test
    void usarTokenInexistenteDa400() {
        when(repositorio.findByTokenHash(anyString())).thenReturn(Optional.empty());

        invalido("nada", "NovaSenhaForte#26");
    }

    @Test
    void usarDuasVezesDa400() {
        existente("abc").setUsadoEm(AGORA.minusSeconds(10));

        invalido("abc", "NovaSenhaForte#26");
    }

    @Test
    void usarExpiradoDa400() {
        existente("abc").setExpiraEm(AGORA);

        invalido("abc", "NovaSenhaForte#26");
    }

    @Test
    void usarAnuladoDa400() {
        existente("abc").setAnuladoEm(AGORA.minusSeconds(10));

        invalido("abc", "NovaSenhaForte#26");
    }

    @Test
    void usarSenhaCurtaDa422ComAMensagemDaPolitica() {
        RedefinicaoSenha r = existente("abc");

        assertThatThrownBy(() -> servico.usar("abc", "Curta#2027x")).isInstanceOf(RegraNegocioException.class)
                .hasMessage("A senha deve ter entre 12 e 72 caracteres.");
        verify(codificador, never()).encode(anyString());
        assertThat(r.getUsadoEm()).isNull();
    }

    @Test
    void usarSenhaSemSimboloDa422EOLinkContinuaPorUsar() {
        RedefinicaoSenha r = existente("abc");

        assertThatThrownBy(() -> servico.usar("abc", "Abcdefgh1234")).isInstanceOf(RegraNegocioException.class)
                .hasMessage("A senha precisa de um símbolo (por exemplo # ! @ ?).");
        assertThat(r.getUsadoEm()).isNull();
    }
}
