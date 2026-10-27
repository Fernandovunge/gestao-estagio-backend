package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.identity.dto.ContaResumoResponse;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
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
    private GestaoContasService servico;
    private final Authentication admin = autenticacao(1, "ADMIN");

    @BeforeEach
    void preparar() {
        servico = new GestaoContasService(usuarioRepository, new UsuarioAtual(usuarioRepository));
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
        conta(2, "ADMIN");
        when(usuarioRepository.countByPapeis_NomeAndContaAtivaTrue("ADMIN")).thenReturn(1L);

        assertThatThrownBy(() -> servico.definirAtiva(2L, false, admin))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não é possível desativar o último administrador ativo.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void desativaOutroAdminQuandoHaMaisAtivos() {
        conta(1, "ADMIN");
        Usuario outro = conta(2, "ADMIN");
        when(usuarioRepository.countByPapeis_NomeAndContaAtivaTrue("ADMIN")).thenReturn(2L);

        servico.definirAtiva(2L, false, admin);

        assertThat(outro.getContaAtiva()).isFalse();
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
}
