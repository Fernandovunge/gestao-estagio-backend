package com.insutec.gestao_estagios.orientadores.service;

import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.orientadores.dto.CriarOrientadorRequest;
import com.insutec.gestao_estagios.orientadores.dto.OrientadorResponse;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.*;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.identity.service.AlteracaoEmailConsulta;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrientadorServiceTest {

    @Mock private OrientadorRepository orientadorRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;
    @Mock private EstagioRepository estagioRepository;
    @Mock private AlteracaoEmailConsulta emailPendente;
    @InjectMocks private OrientadorService orientadorService;

    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");

    @BeforeEach
    void preparar() {
        lenient().when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        lenient().when(orientadorRepository.save(any(Orientador.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void criarOrientadorFicaNaInstituicaoDoAutor() {
        Usuario usuario = usuario(20, "doc@insutec.ao", "ORIENTADOR");
        usuario.setInstituicao(insutec);
        when(contaService.criarConta(any()))
                .thenReturn(new ContaService.ContaCriada(usuario, "Senha1234567"));

        ContaCriadaResponse resposta = orientadorService.criar(
                new CriarOrientadorRequest("Docente", "doc@insutec.ao", " Informática "),
                coordenacao);

        ArgumentCaptor<ContaService.NovaConta> conta = ArgumentCaptor.forClass(ContaService.NovaConta.class);
        verify(contaService).criarConta(conta.capture());
        assertThat(conta.getValue().papel()).isEqualTo("ORIENTADOR");
        assertThat(conta.getValue().instituicao()).isSameAs(insutec);

        ArgumentCaptor<Orientador> orientador = ArgumentCaptor.forClass(Orientador.class);
        verify(orientadorRepository).save(orientador.capture());
        assertThat(orientador.getValue().getDepartamento()).isEqualTo("Informática");

        assertThat(resposta.papel()).isEqualTo("ORIENTADOR");
        assertThat(resposta.senhaTemporaria()).isEqualTo("Senha1234567");
    }

    @Test
    void desativarOrientadorDeOutraInstituicaoLancaNaoEncontrado() {
        when(orientadorRepository.findByIdAndUsuario_Instituicao_Id(20L, 1L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> orientadorService.definirAtivo(20L, false, coordenacao))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void desativarOrientadorDesativaAConta() {
        Usuario usuario = usuario(20, "doc@insutec.ao", "ORIENTADOR");
        Orientador orientador = new Orientador();
        orientador.setId(20L);
        orientador.setUsuario(usuario);
        when(orientadorRepository.findByIdAndUsuario_Instituicao_Id(20L, 1L))
                .thenReturn(Optional.of(orientador));

        OrientadorResponse resposta = orientadorService.definirAtivo(20L, false, coordenacao);

        assertThat(resposta.contaAtiva()).isFalse();
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void listarFiltraPorInstituicao() {
        Pageable pagina = PageRequest.of(0, 10);
        Usuario usuario = usuario(20, "doc@insutec.ao", "ORIENTADOR");
        Orientador orientador = new Orientador();
        orientador.setId(20L);
        orientador.setUsuario(usuario);
        when(orientadorRepository.pesquisar(1L, "doc", pagina))
                .thenReturn(new PageImpl<>(List.of(orientador)));

        Page<OrientadorResponse> resposta = orientadorService.listar(" doc ", pagina, coordenacao);

        assertThat(resposta.getContent()).extracting(OrientadorResponse::id).containsExactly(20L);
    }

    @Test
    void listarTrazEstagiosAtivosComUmaContagem() {
        Pageable pagina = PageRequest.of(0, 10);
        Orientador a = new Orientador();
        a.setId(20L);
        a.setUsuario(usuario(20, "a@insutec.ao", "ORIENTADOR"));
        Orientador b = new Orientador();
        b.setId(21L);
        b.setUsuario(usuario(21, "b@insutec.ao", "ORIENTADOR"));
        when(orientadorRepository.pesquisar(1L, "", pagina)).thenReturn(new PageImpl<>(List.of(a, b)));
        when(estagioRepository.contarAtivosPorOrientador(List.of(20L, 21L))).thenReturn(List.<Object[]>of(new Object[]{20L, 2L}));

        Page<OrientadorResponse> r = orientadorService.listar(null, pagina, coordenacao);

        assertThat(r.getContent()).extracting(OrientadorResponse::estagiosAtivos).containsExactly(2L, 0L);
        org.mockito.Mockito.verify(estagioRepository, org.mockito.Mockito.times(1)).contarAtivosPorOrientador(org.mockito.ArgumentMatchers.anyCollection());
    }
}
