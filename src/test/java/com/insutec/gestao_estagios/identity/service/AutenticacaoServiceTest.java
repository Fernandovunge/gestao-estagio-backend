package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.config.JwtProperties;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.dto.LoginRequest;
import com.insutec.gestao_estagios.identity.dto.LoginResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AutenticacaoServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private EstudanteRepository estudanteRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    @Mock private JwtProperties propriedades;

    @InjectMocks
    private AutenticacaoService autenticacaoService;

    private Usuario usuarioAtivo() {
        Usuario usuario = new Usuario();
        usuario.setId(1L);
        usuario.setEmail("aluno@insutec.ao");
        usuario.setHashSenha("hash");
        return usuario;
    }

    @Test
    void loginPorNumeroDeEstudanteComLetrasMaiusculas() {
        Usuario usuario = usuarioAtivo();
        Estudante estudante = new Estudante(usuario, "INF2024A01");

        when(estudanteRepository.findByNumeroEstudanteIgnoreCase("INF2024A01"))
                .thenReturn(Optional.of(estudante));
        when(passwordEncoder.matches("senha", "hash")).thenReturn(true);
        when(jwtService.gerarToken(any())).thenReturn("token");

        LoginResponse resposta = autenticacaoService.autenticar(
                new LoginRequest("  INF2024A01 ", "senha"));

        assertThat(resposta.token()).isEqualTo("token");
    }

    @Test
    void loginPorEmailNormalizaParaMinusculas() {
        Usuario usuario = usuarioAtivo();

        when(estudanteRepository.findByNumeroEstudanteIgnoreCase("Aluno@INSUTEC.ao"))
                .thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("aluno@insutec.ao"))
                .thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("senha", "hash")).thenReturn(true);
        when(jwtService.gerarToken(any())).thenReturn("token");

        autenticacaoService.autenticar(
                new LoginRequest("Aluno@INSUTEC.ao", "senha"));

        verify(usuarioRepository).findByEmail("aluno@insutec.ao");
    }
}
