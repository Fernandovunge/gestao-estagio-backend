package com.insutec.gestao_estagios.config;

import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.repository.PapelRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ADMIN inicial: com uma senha fraca na configuração não se cria a conta, e a senha nunca vai para o log. */
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class InicializadorAdministradorTest {

    @Mock private UsuarioRepository usuarios;
    @Mock private PapelRepository papeis;
    @Mock private PasswordEncoder codificador;

    private InicializadorAdministrador inicializador(String senha) {
        lenient().when(usuarios.existsByPapeis_Nome("ADMIN")).thenReturn(false);
        lenient().when(usuarios.existsByEmail(any())).thenReturn(false);
        Papel admin = org.springframework.beans.BeanUtils.instantiateClass(Papel.class);
        admin.setNome("ADMIN");
        lenient().when(papeis.findByNome("ADMIN")).thenReturn(Optional.of(admin));
        lenient().when(codificador.encode(any())).thenReturn("hash");
        return new InicializadorAdministrador(usuarios, papeis, codificador, "Administrador Geral", "admin@insutec.ao", senha);
    }

    @Test
    void senhaFracaNaoCriaAContaERegistaOMotivoSemASenha(CapturedOutput saida) {
        inicializador("aaaaaaaaaaaaz").run(new DefaultApplicationArguments());

        verify(usuarios, never()).save(any());
        assertThat(saida.getOut()).contains("A senha inicial do ADMIN não cumpre a política")
                .contains("A senha precisa de uma letra maiúscula e de uma minúscula.")
                .doesNotContain("aaaaaaaaaaaaz");
    }

    @Test
    void senhaForteCriaAConta() {
        inicializador("Gestor#Kz2027x").run(new DefaultApplicationArguments());

        verify(usuarios).save(any());
    }

    @Test
    void comADMINJaExistenteNaoAvaliaASenhaNemRegistaErro(CapturedOutput saida) {
        when(usuarios.existsByPapeis_Nome("ADMIN")).thenReturn(true);
        new InicializadorAdministrador(usuarios, papeis, codificador, "Administrador Geral", "admin@insutec.ao", "aaaaaaaaaaaaz")
                .run(new DefaultApplicationArguments());

        verify(usuarios, never()).save(any());
        assertThat(saida.getOut()).doesNotContain("não cumpre a política");
    }
}
