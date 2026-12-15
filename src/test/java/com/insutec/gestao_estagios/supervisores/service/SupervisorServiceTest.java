package com.insutec.gestao_estagios.supervisores.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.supervisores.dto.CriarSupervisorRequest;
import com.insutec.gestao_estagios.supervisores.entity.Supervisor;
import com.insutec.gestao_estagios.supervisores.repository.SupervisorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import com.insutec.gestao_estagios.identity.service.AlteracaoEmailConsulta;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupervisorServiceTest {

    @Mock private SupervisorRepository supervisorRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private AlteracaoEmailConsulta emailPendente;
    @InjectMocks private SupervisorService supervisorService;

    private final Authentication empresaAutenticada = autenticacao(4, "EMPRESA");
    private Empresa empresa;

    @BeforeEach
    void preparar() {
        empresa = new Empresa();
        empresa.setId(10L);
        empresa.setNome("Tech Angola");
        lenient().when(empresaAtual.obter(empresaAutenticada)).thenReturn(empresa);
        lenient().when(supervisorRepository.save(any(Supervisor.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void criarSupervisorLigaAEmpresaDoAutor() {
        Usuario usuario = usuario(30, "sup@tech.ao", "SUPERVISOR");
        when(contaService.criarConta(any()))
                .thenReturn(new ContaService.ContaCriada(usuario, "Senha1234567"));

        ContaCriadaResponse resposta = supervisorService.criar(
                new CriarSupervisorRequest("Supervisor", "sup@tech.ao", "Engenheiro", "923000000"),
                empresaAutenticada);

        ArgumentCaptor<ContaService.NovaConta> conta = ArgumentCaptor.forClass(ContaService.NovaConta.class);
        verify(contaService).criarConta(conta.capture());
        assertThat(conta.getValue().papel()).isEqualTo("SUPERVISOR");
        assertThat(conta.getValue().instituicao()).isNull();

        ArgumentCaptor<Supervisor> supervisor = ArgumentCaptor.forClass(Supervisor.class);
        verify(supervisorRepository).save(supervisor.capture());
        assertThat(supervisor.getValue().getEmpresa()).isSameAs(empresa);
        assertThat(supervisor.getValue().getCargo()).isEqualTo("Engenheiro");
        assertThat(supervisor.getValue().getUsuario().getTelefone()).isEqualTo("+244 923 000 000");
        assertThat(resposta.senhaTemporaria()).isEqualTo("Senha1234567");
    }

    @Test
    void desativarSupervisorDeOutraEmpresaLancaNaoEncontrado() {
        when(supervisorRepository.findByIdAndEmpresa_Id(30L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> supervisorService.definirAtivo(30L, false, empresaAutenticada))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void reporSenhaDeSupervisorDeOutraEmpresaLancaNaoEncontrado() {
        when(supervisorRepository.findByIdAndEmpresa_Id(30L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> supervisorService.reporSenha(30L, empresaAutenticada))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(contaService, never()).gerarNovaSenha(any());
    }

    @Test
    void reporSenhaExigeTrocaNoProximoLogin() {
        Usuario usuario = usuario(30, "sup@tech.ao", "SUPERVISOR");
        Supervisor supervisor = new Supervisor();
        supervisor.setId(30L);
        supervisor.setUsuario(usuario);
        supervisor.setEmpresa(empresa);
        when(supervisorRepository.findByIdAndEmpresa_Id(30L, 10L)).thenReturn(Optional.of(supervisor));
        when(contaService.gerarNovaSenha(usuario)).thenReturn("NovaSenha234");

        assertThat(supervisorService.reporSenha(30L, empresaAutenticada).senhaTemporaria())
                .isEqualTo("NovaSenha234");
        verify(contaService).gerarNovaSenha(usuario);
    }
}
