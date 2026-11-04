package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EntregaCredenciaisTest {

    private final EnvioEmail envio = mock(EnvioEmail.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final EntregaCredenciais entrega =
            new EntregaCredenciais(envio, new ModeloEmail("http://localhost:4200"), usuarios);

    @BeforeEach
    void preparar() {
        when(usuarios.findById(7L)).thenReturn(Optional.of(usuario(7, "sup@x.ao", "SUPERVISOR")));
    }

    @Test
    void enviadoDevolveTrue() {
        when(envio.enviar(any())).thenReturn(true);

        assertThat(entrega.senha("a@x.ao", "Ana", "Tmp#1")).isTrue();
        verify(envio).enviar(argThat(e -> e.para().equals("a@x.ao") && e.texto().contains("Tmp#1")));
    }

    @Test
    void desligadoOuFalhaDevolveFalse() {
        when(envio.enviar(any())).thenReturn(false);

        assertThat(entrega.senha("a@x.ao", "Ana", "Tmp#1")).isFalse();
        assertThat(entrega.convite("rh@x.ao", "Empresa", "http://l", Instant.now())).isFalse();
    }

    @Test
    void semSenhaNaoEnvia() {
        assertThat(entrega.senha("a@x.ao", "Ana", null)).isFalse();
        verifyNoInteractions(envio);
    }

    @Test
    void senhaRepostaProcuraODono() {
        when(envio.enviar(any())).thenReturn(true);

        assertThat(entrega.senhaReposta(7L, "Nova#1")).isTrue();
        verify(envio).enviar(argThat(e -> e.para().equals("sup@x.ao") && e.assunto().equals("Nova senha temporária")));
    }

    @Test
    void conviteLevaOLink() {
        when(envio.enviar(any())).thenReturn(true);

        assertThat(entrega.convite("rh@x.ao", "Empresa", "http://localhost:4200/ativar-conta?token=t",
                Instant.parse("2026-11-06T09:00:00Z"))).isTrue();
        verify(envio).enviar(argThat(e -> e.texto().contains("token=t")));
    }
}
