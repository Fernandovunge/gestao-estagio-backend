package com.insutec.gestao_estagios.identity.controller;

import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.identity.dto.CriarContaRequest;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.identity.service.GestaoContasService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.notificacao.service.EntregaCredenciais;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.Authentication;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import com.insutec.gestao_estagios.identity.dto.SenhaRepostaResponse;
import com.insutec.gestao_estagios.identity.service.AlteracaoEmailService;
import com.insutec.gestao_estagios.identity.service.RedefinicaoSenhaService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UsuarioControllerTest {

    private final EntregaCredenciais entrega = mock(EntregaCredenciais.class);
    private final ContaService contas = mock(ContaService.class);
    private final RedefinicaoSenhaService redefinicao =
            mock(RedefinicaoSenhaService.class);
    private final UsuarioController controller = new UsuarioController(entrega, contas, mock(GestaoContasService.class), redefinicao,
            mock(AlteracaoEmailService.class));
    private final Authentication admin = autenticacao(1, "ADMIN");

    @Test
    void criarAdminCriaContaComPapelAdmin() {
        Instituicao insutec = instituicao(1, "INSUTEC");
        when(contas.instituicaoDoAutor(admin)).thenReturn(insutec);
        when(contas.criarConta(any())).thenReturn(new ContaService.ContaCriada(usuario(9, "novo@insutec.ao", "ADMIN"), "Tmp#1234"));
        when(entrega.senha("novo@insutec.ao", "Utilizador 9", "Tmp#1234")).thenReturn(true);

        ContaCriadaResponse r = controller.criarAdmin(new CriarContaRequest("Novo Admin", "novo@insutec.ao"), admin);

        ArgumentCaptor<ContaService.NovaConta> nova = ArgumentCaptor.forClass(ContaService.NovaConta.class);
        verify(contas).criarConta(nova.capture());
        assertThat(nova.getValue().papel()).isEqualTo("ADMIN");
        assertThat(nova.getValue().instituicao()).isSameAs(insutec);
        assertThat(r.papel()).isEqualTo("ADMIN");
        assertThat(r.credenciaisEnviadas()).isTrue();
        assertThat(r.senhaTemporaria()).isNull();
    }

    @Test
    void reporSenhaDeAdminEnviaOLink() {
        var resposta = new SenhaRepostaResponse(2L, null, true);
        when(redefinicao.ehAdmin(2L)).thenReturn(true);
        when(redefinicao.pedir(2L, admin)).thenReturn(resposta);

        assertThat(controller.reporSenha(2L, admin)).isSameAs(resposta);
        verify(contas, never()).reporSenha(any(), any());
    }

    @Test
    void reporSenhaDeOutraContaContinuaComSenhaTemporaria() {
        when(redefinicao.ehAdmin(5L)).thenReturn(false);
        when(contas.reporSenha(5L, admin)).thenReturn("Tmp#1");

        assertThat(controller.reporSenha(5L, admin).senhaTemporaria()).isEqualTo("Tmp#1");
        verify(redefinicao, never()).pedir(any(), any());
    }
}
