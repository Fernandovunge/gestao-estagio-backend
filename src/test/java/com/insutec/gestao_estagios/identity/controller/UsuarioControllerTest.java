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
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UsuarioControllerTest {

    private final EntregaCredenciais entrega = mock(EntregaCredenciais.class);
    private final ContaService contas = mock(ContaService.class);
    private final UsuarioController controller = new UsuarioController(entrega, contas, mock(GestaoContasService.class));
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
}
