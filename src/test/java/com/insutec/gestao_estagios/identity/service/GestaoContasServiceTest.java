package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.identity.dto.ContaResumoResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.seguranca.acessos.SituacaoAcessoContas;
import java.time.Instant;
import java.util.Map;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.times;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GestaoContasServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private SituacaoAcessoContas situacao;
    @Mock private EmpresaRepository empresas;
    private GestaoContasService servico;
    private final Authentication admin = autenticacao(1, "ADMIN");

    @BeforeEach
    void preparar() {
        servico = new GestaoContasService(usuarioRepository, new UsuarioAtual(usuarioRepository), situacao, empresas);
        lenient().when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Usuario conta(long id, String papel) {
        Usuario u = usuario(id, papel.toLowerCase() + id + "@x.ao", papel);
        u.setContaAtiva(true);
        lenient().when(usuarioRepository.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    @Test
    void desativarContaDeEstudante() {
        conta(1, "ADMIN");
        Usuario aluno = conta(5, "ESTUDANTE");

        ContaResumoResponse resposta = servico.definirAtiva(5L, false, admin);

        assertThat(aluno.getContaAtiva()).isFalse();
        assertThat(resposta.contaAtiva()).isFalse();
        assertThat(resposta.papeis()).containsExactly("ESTUDANTE");
    }

    @Test
    void adminNaoSeDesativaASiProprio() {
        conta(1, "ADMIN");

        assertThatThrownBy(() -> servico.definirAtiva(1L, false, admin))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não pode desativar a sua própria conta.");
    }

    @Test
    void naoDesativaOUltimoAdminAtivo() {
        conta(1, "ADMIN");
        Usuario ultimo = conta(2, "ADMIN");
        when(usuarioRepository.adminsAtivosParaAtualizar()).thenReturn(List.of(ultimo));

        assertThatThrownBy(() -> servico.definirAtiva(2L, false, admin))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não é possível desativar o último administrador ativo.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void desativaOutroAdminQuandoHaMaisAtivos() {
        Usuario autor = conta(1, "ADMIN");
        Usuario outro = conta(2, "ADMIN");
        when(usuarioRepository.adminsAtivosParaAtualizar()).thenReturn(List.of(autor, outro));

        servico.definirAtiva(2L, false, admin);

        assertThat(outro.getContaAtiva()).isFalse();
    }

    // A empresa escolhe a senha no registo (2026-12-04): ativar a conta em Contas não pode saltar a aprovação.
    private Usuario contaDeEmpresa(EstadoAprovacaoEmpresa estado, boolean empresaAtiva) {
        Usuario u = conta(8, "EMPRESA");
        u.setContaAtiva(false);
        Empresa e = new Empresa();
        e.setEstadoAprovacao(estado);
        e.setContaAtiva(empresaAtiva);
        lenient().when(empresas.findByUsuarioResponsavel_Id(8L)).thenReturn(Optional.of(e));
        return u;
    }

    @Test
    void naoAtivaAContaDeUmaEmpresaPorAprovar() {
        conta(1, "ADMIN");
        Usuario rh = contaDeEmpresa(EstadoAprovacaoEmpresa.PENDENTE, false);

        assertThatThrownBy(() -> servico.definirAtiva(8L, true, admin))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Esta conta é de uma empresa por aprovar ou desativada. Trate da empresa em Empresas.");
        assertThat(rh.getContaAtiva()).isFalse();
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void naoAtivaAContaDeUmaEmpresaDesativada() {
        conta(1, "ADMIN");
        contaDeEmpresa(EstadoAprovacaoEmpresa.APROVADA, false);

        assertThatThrownBy(() -> servico.definirAtiva(8L, true, admin)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void ativaAContaDeUmaEmpresaAprovadaEAtiva() {
        conta(1, "ADMIN");
        contaDeEmpresa(EstadoAprovacaoEmpresa.APROVADA, true);

        assertThat(servico.definirAtiva(8L, true, admin).contaAtiva()).isTrue();
    }

    @Test
    void reativarAPropriaContaNaoEhBloqueado() {
        conta(1, "ADMIN");

        assertThat(servico.definirAtiva(1L, true, admin).contaAtiva()).isTrue();
    }

    @Test
    void obterContaInexistenteLancaNaoEncontrado() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.obter(99L))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void listarNormalizaFiltros() {
        Pageable pagina = PageRequest.of(0, 10);
        Usuario aluno = usuario(5, "ana@x.ao", "ESTUDANTE");
        when(usuarioRepository.pesquisar("ESTUDANTE", "ana", true, pagina))
                .thenReturn(new PageImpl<>(List.of(aluno)));

        var resposta = servico.listar(" estudante ", "  ana ", true, pagina);

        assertThat(resposta.getContent()).extracting(ContaResumoResponse::email).containsExactly("ana@x.ao");
    }

    @Test
    void listarSemFiltrosPassaNulosEVazio() {
        Pageable pagina = PageRequest.of(0, 10);
        when(usuarioRepository.pesquisar(null, "", null, pagina)).thenReturn(new PageImpl<>(List.of()));

        assertThat(servico.listar(null, null, null, pagina)).isEmpty();
    }

    @Test
    void listarPreencheBloqueioEUltimoAcesso() {
        Usuario a = conta(5, "ESTUDANTE");
        Usuario b = conta(6, "ORIENTADOR");
        Instant ate = Instant.parse("2026-11-04T10:19:00Z");
        Instant login = Instant.parse("2026-11-04T08:55:00Z");
        when(usuarioRepository.pesquisar(any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(a, b)));
        when(situacao.bloqueadasAte(anyCollection())).thenReturn(Map.of(5L, ate));
        when(situacao.ultimosAcessos(anyCollection())).thenReturn(Map.of(6L, login));

        List<ContaResumoResponse> r = servico.listar(null, null, null, PageRequest.of(0, 20)).getContent();

        assertThat(r.get(0).bloqueadaAte()).isEqualTo(ate);
        assertThat(r.get(0).ultimoAcesso()).isNull();
        assertThat(r.get(1).bloqueadaAte()).isNull();
        assertThat(r.get(1).ultimoAcesso()).isEqualTo(login);
    }

    @Test
    void listarFazUmaConsultaPorCampo() {
        List<Usuario> contas = List.of(conta(5, "ESTUDANTE"), conta(6, "ESTUDANTE"), conta(7, "ESTUDANTE"));
        when(usuarioRepository.pesquisar(any(), any(), any(), any())).thenReturn(new PageImpl<>(contas));
        when(situacao.bloqueadasAte(anyCollection())).thenReturn(Map.of());
        when(situacao.ultimosAcessos(anyCollection())).thenReturn(Map.of());

        servico.listar(null, null, null, PageRequest.of(0, 20));

        verify(situacao, times(1)).bloqueadasAte(List.of(5L, 6L, 7L));
        verify(situacao, times(1)).ultimosAcessos(List.of(5L, 6L, 7L));
    }

    @Test
    void obterTambemPreencheOsCampos() {
        conta(5, "ESTUDANTE");
        Instant ate = Instant.parse("2026-11-04T10:19:00Z");
        when(situacao.bloqueadasAte(List.of(5L))).thenReturn(Map.of(5L, ate));
        when(situacao.ultimosAcessos(List.of(5L))).thenReturn(Map.of());

        assertThat(servico.obter(5L).bloqueadaAte()).isEqualTo(ate);
    }
}
