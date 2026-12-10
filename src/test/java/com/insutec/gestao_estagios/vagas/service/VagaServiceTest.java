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

    @Mock
    private com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository candidaturas;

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
                2, limite, null, null, null);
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

    // ---------- Fase 4 C: resumo por etapa em /vagas/minhas ----------

    private Vaga vagaPublicada(long id) {
        Vaga v = new Vaga();
        v.setId(id);
        v.setEmpresa(empresa);
        v.setTitulo("Vaga " + id);
        v.setEstado(EstadoVaga.PUBLICADA);
        return v;
    }

    @Test
    void minhasTrazResumoPorEtapaNumaSoConsulta() {
        when(empresaAtual.obter(autenticacao)).thenReturn(empresa);
        var pagina = org.springframework.data.domain.PageRequest.of(0, 20);
        when(vagaRepository.findByEmpresa_IdOrderByCriadoEmDesc(10L, pagina))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(vagaPublicada(1), vagaPublicada(2))));
        when(candidaturas.contarPorVagaEEstado(java.util.List.of(1L, 2L))).thenReturn(java.util.List.of(
                new Object[]{1L, com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.SUBMETIDA, 3L},
                new Object[]{1L, com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.EM_ENTREVISTA, 2L},
                new Object[]{1L, com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.APROVADA, 1L},
                new Object[]{1L, com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.CONFIRMADA, 1L},
                new Object[]{1L, com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.REPROVADA, 4L}));

        var r = vagaService.listarMinhasVagas(autenticacao, null, pagina).getContent();

        assertThat(r.get(0).candidaturas()).isEqualTo(new com.insutec.gestao_estagios.vagas.dto.ResumoCandidaturas(3, 2, 1, 1));
        assertThat(r.get(1).candidaturas()).isEqualTo(new com.insutec.gestao_estagios.vagas.dto.ResumoCandidaturas(0, 0, 0, 0));
        org.mockito.Mockito.verify(candidaturas, org.mockito.Mockito.times(1)).contarPorVagaEEstado(any());
    }

    @Test
    void minhasFiltraPorEstado() {
        when(empresaAtual.obter(autenticacao)).thenReturn(empresa);
        var pagina = org.springframework.data.domain.PageRequest.of(0, 20);
        when(vagaRepository.findByEmpresa_IdAndEstadoOrderByCriadoEmDesc(10L, EstadoVaga.RASCUNHO, pagina))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of()));
        assertThat(vagaService.listarMinhasVagas(autenticacao, EstadoVaga.RASCUNHO, pagina).getContent()).isEmpty();
        org.mockito.Mockito.verify(candidaturas, org.mockito.Mockito.never()).contarPorVagaEEstado(any());
    }

    @Test
    void respostaPublicaSemResumo() {
        assertThat(vagaService.paraResposta(vagaPublicada(4)).candidaturas()).isNull();
    }
}

