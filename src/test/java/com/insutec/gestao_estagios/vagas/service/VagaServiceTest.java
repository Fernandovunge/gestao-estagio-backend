package com.insutec.gestao_estagios.vagas.service;

import static org.mockito.Mockito.verify;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.candidaturas.service.EncerramentoCandidaturas;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.dto.RegistrarVagaRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VagaServiceTest {

    @Mock
    private VagaRepository vagaRepository;

    @Mock
    private EmpresaAtual empresaAtual;

    @Mock
    private EncerramentoCandidaturas encerramento;

    @Mock
    private MarcadorVetores marcador;

    @InjectMocks
    private VagaService vagaService;

    // O JWT guarda o ID do utilizador no "subject".
    private final Authentication autenticacao =
            new TestingAuthenticationToken("5", null, "ROLE_EMPRESA");

    private Empresa empresa;

    @BeforeEach
    void preparar() {
        empresa = new Empresa();
        empresa.setId(10L);
        empresa.setNome("Empresa X");
        empresa.setContaAtiva(true);
        empresa.setEstadoAprovacao(EstadoAprovacaoEmpresa.APROVADA);
    }

    private RegistrarVagaRequest pedido(String modalidade, LocalDate limite) {
        return new RegistrarVagaRequest(
                "Estágio Java", "Descrição", "Spring",
                "Engenharia Informática", modalidade, "Luanda",
                2, limite);
    }

    @Test
    void registarVagaFicaEmRascunhoNaEmpresaDoAutor() {
        when(empresaAtual.obter(autenticacao)).thenReturn(empresa);
        when(vagaRepository.save(any(Vaga.class))).thenAnswer(inv -> {
            Vaga v = inv.getArgument(0);
            v.setId(1L); // como a base de dados (IDENTITY)
            return v;
        });

        VagaResponse resposta = vagaService.registarVaga(
                pedido("remoto", LocalDate.now().plusDays(10)),
                autenticacao);

        assertThat(resposta.empresaId()).isEqualTo(10L);
        assertThat(resposta.modalidade()).isEqualTo("REMOTO");
        assertThat(resposta.estado()).isEqualTo(EstadoVaga.RASCUNHO);
    }

    @Test
    void modalidadeInvalidaEhRegraDeNegocio() {
        when(empresaAtual.obter(autenticacao)).thenReturn(empresa);

        assertThatThrownBy(() -> vagaService.registarVaga(
                pedido("NAVIO", LocalDate.now().plusDays(10)),
                autenticacao))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void publicarVagaDeOutraEmpresaEhAcessoNegado() {
        Empresa outra = new Empresa();
        outra.setId(99L);

        Vaga vaga = new Vaga();
        vaga.setId(1L);
        vaga.setEmpresa(outra);
        vaga.setEstado(EstadoVaga.RASCUNHO);
        vaga.setDataLimiteCandidatura(LocalDate.now().plusDays(5));

        when(empresaAtual.obter(autenticacao)).thenReturn(empresa);
        when(vagaRepository.findById(1L)).thenReturn(Optional.of(vaga));

        assertThatThrownBy(() -> vagaService.publicarVaga(1L, autenticacao))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void vagaInexistenteEhRecursoNaoEncontrado() {
        when(vagaRepository.findById(42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> vagaService.obterVagaPublicada(42L))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void encerrarVagaEncerraCandidaturasAtivas() {
        Vaga vaga = new Vaga();
        vaga.setId(1L);
        vaga.setEmpresa(empresa);
        vaga.setEstado(EstadoVaga.PUBLICADA);
        when(empresaAtual.obter(autenticacao)).thenReturn(empresa);
        when(vagaRepository.findById(1L)).thenReturn(Optional.of(vaga));
        when(vagaRepository.save(any(Vaga.class))).thenAnswer(inv -> inv.getArgument(0));

        vagaService.encerrarVaga(1L, autenticacao);

        org.mockito.Mockito.verify(encerramento)
                .encerrarAtivasDaVaga(1L, "Encerrada automaticamente: a vaga foi encerrada pela empresa.");
    }

    @Test
    void registarVagaMarcaVetor() {
        when(empresaAtual.obter(autenticacao)).thenReturn(empresa);
        when(vagaRepository.save(any(Vaga.class))).thenAnswer(inv -> {
            Vaga v = inv.getArgument(0);
            v.setId(33L);
            return v;
        });
        VagaResponse resposta = vagaService.registarVaga(pedido("remoto", LocalDate.now().plusDays(10)), autenticacao);
        verify(marcador).vaga(33L);
        assertThat(resposta.competencias()).isEmpty();
        assertThat(resposta.cursosAlvo()).isEmpty();
    }
}
