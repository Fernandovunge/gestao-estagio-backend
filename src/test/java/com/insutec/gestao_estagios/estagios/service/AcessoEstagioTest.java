package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.*;
import com.insutec.gestao_estagios.apoio.Fabrica;
import com.insutec.gestao_estagios.estagios.CenarioEstagio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcessoEstagioTest {

    @Mock private EstagioRepository estagioRepository;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;

    private AcessoEstagio acesso;
    private Estagio estagio;

    @BeforeEach
    void preparar() {
        acesso = new AcessoEstagio(estagioRepository, new UsuarioAtual(usuarioRepository), empresaAtual, contaService);
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        lenient().when(estagioRepository.findById(1L)).thenReturn(Optional.of(estagio));
        lenient().when(estagioRepository.findByIdParaAtualizar(1L)).thenReturn(Optional.of(estagio));
    }

    private void nao(Authentication autor) {
        assertThatThrownBy(() -> acesso.paraLeitura(1L, autor))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Estágio não encontrado.");
    }

    @Test
    void orientadorDoInternoEDaParceira() {
        Authentication prof = autenticacao(30, "ORIENTADOR");
        lenient().when(usuarioRepository.findById(30L)).thenReturn(Optional.of(
                Fabrica.usuario(30, "prof@x.ao", "ORIENTADOR")));
        // Numa empresa parceira o orientador só acompanha: não é acompanhante nem escreve o plano.
        assertThat(acesso.ehAcompanhante(estagio, prof)).isFalse();
        assertThatThrownBy(() -> acesso.doAutorDoPlano(1L, prof)).isInstanceOf(RecursoNaoEncontradoException.class);

        estagio.setInterno(true);
        estagio.setSupervisor(null);
        assertThat(acesso.ehAcompanhante(estagio, prof)).isTrue();
        assertThat(acesso.doAutorDoPlano(1L, prof)).isSameAs(estagio);

        // A empresa (mesmo com o NIF da do estágio) não tem papel num interno.
        Authentication rh = autenticacao(40, "EMPRESA");
        lenient().when(empresaAtual.obter(rh)).thenReturn(estagio.getEmpresa());
        nao(rh);
    }

    @Test
    void estudanteVeSoOSeu() {
        assertThat(acesso.paraLeitura(1L, autenticacao(10, "ESTUDANTE"))).isSameAs(estagio);
        assertThat(acesso.doEstudante(1L, autenticacao(10, "ESTUDANTE"))).isSameAs(estagio);
        nao(autenticacao(11, "ESTUDANTE"));
    }

    @Test
    void empresaVeOsDaSuaEmpresa() {
        Authentication rh = autenticacao(40, "EMPRESA");
        when(empresaAtual.obter(rh)).thenReturn(empresa(3));
        assertThat(acesso.paraLeitura(1L, rh)).isSameAs(estagio);

        Authentication outra = autenticacao(41, "EMPRESA");
        when(empresaAtual.obter(outra)).thenReturn(empresa(4));
        nao(outra);
    }

    @Test
    void supervisorAnteriorDeixaDeVer() {
        assertThat(acesso.doAcompanhante(1L, autenticacao(20, "SUPERVISOR"))).isSameAs(estagio);
        estagio.setSupervisor(supervisor(21, estagio.getEmpresa()));
        nao(autenticacao(20, "SUPERVISOR"));
    }

    @Test
    void orientadorVeSoOsAtribuidos() {
        assertThat(acesso.doOrientador(1L, autenticacao(30, "ORIENTADOR"))).isSameAs(estagio);
        nao(autenticacao(31, "ORIENTADOR"));
    }

    @Test
    void coordenacaoDeOutraInstituicaoRecebe404() {
        Authentication coord = autenticacao(50, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(coord)).thenReturn(INSUTEC);
        assertThat(acesso.daCoordenacao(1L, coord)).isSameAs(estagio);

        Authentication outra = autenticacao(51, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(outra)).thenReturn(OUTRA);
        nao(outra);
    }

    @Test
    void adminVeTodos() {
        assertThat(acesso.paraLeitura(1L, autenticacao(1, "ADMIN"))).isSameAs(estagio);
    }

    @Test
    void inexistenteDa404() {
        when(estagioRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> acesso.paraLeitura(99L, autenticacao(1, "ADMIN")))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void orientadorDoExternoEAcompanhante() {
        Estagio externo = CenarioEstagio.estagioExterno(2);
        when(estagioRepository.findByIdParaAtualizar(2L)).thenReturn(Optional.of(externo));
        assertThat(acesso.doAcompanhante(2L, autenticacao(30, "ORIENTADOR"))).isSameAs(externo);
        assertThat(acesso.ehAcompanhante(externo, autenticacao(30, "ORIENTADOR"))).isTrue();
    }

    @Test
    void orientadorDeEstagioNormalNaoEAcompanhante() {
        assertThatThrownBy(() -> acesso.doAcompanhante(1L, autenticacao(30, "ORIENTADOR")))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThat(acesso.ehAcompanhante(estagio, autenticacao(30, "ORIENTADOR"))).isFalse();
    }

    @Test
    void supervisorContinuaAcompanhanteNoNormal() {
        assertThat(acesso.doAcompanhante(1L, autenticacao(20, "SUPERVISOR"))).isSameAs(estagio);
    }

    @Test
    void empresaComOMesmoNifNaoMexeNoEstagioExterno() {
        Estagio externo = CenarioEstagio.estagioExterno(2);
        when(estagioRepository.findById(2L)).thenReturn(Optional.of(externo));
        when(estagioRepository.findByIdParaAtualizar(2L)).thenReturn(Optional.of(externo));
        Authentication rh = autenticacao(40, "EMPRESA");
        lenient().when(empresaAtual.obter(rh)).thenReturn(empresa(3));
        assertThatThrownBy(() -> acesso.paraLeitura(2L, rh)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> acesso.daEmpresa(2L, rh)).isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
