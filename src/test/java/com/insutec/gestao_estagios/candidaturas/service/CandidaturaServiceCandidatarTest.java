package com.insutec.gestao_estagios.candidaturas.service;

import static org.mockito.Mockito.mock;
import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.ia.compatibilidade.Elegibilidade;
import com.insutec.gestao_estagios.ia.compatibilidade.Leitor;
import com.insutec.gestao_estagios.ia.compatibilidade.ServicoCompatibilidade;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.EstadoCompatibilidade;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.verify;
import com.insutec.gestao_estagios.candidaturas.CandidaturasProperties;
import com.insutec.gestao_estagios.candidaturas.dto.CandidatarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.candidaturas.service.Cenario.*;
import com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CandidaturaServiceCandidatarTest {

    @Mock private ApplicationEventPublisher eventos;
    @Mock private CandidaturaRepository candidaturaRepository;
    @Mock private VagaRepository vagaRepository;
    @Mock private EstudanteAtual estudanteAtual;
    @Mock private DocumentacaoService documentacaoService;
    @Mock private ServicoCompatibilidade compatibilidade;
    @Mock private EstagioRepository estagios;
    @Mock private EstagioExternoAtivo externo;

    private CandidaturaService servico;
    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private Estudante estudante;
    private Vaga vaga;

    @BeforeEach
    void preparar() {
        servico = new CandidaturaService(candidaturaRepository, vagaRepository, estudanteAtual,
                documentacaoService, new CandidaturasProperties(), new CandidaturaMapper(mock(EstagioRepository.class)), null, null, compatibilidade,
                estagios, null, externo, eventos);
        estudante = estudante(10);
        vaga = vaga(5, empresa(3), 2);
        lenient().when(estudanteAtual.obter(aluno)).thenReturn(estudante);
        lenient().when(vagaRepository.findById(5L)).thenReturn(Optional.of(vaga));
        lenient().when(documentacaoService.situacao(10L))
                .thenReturn(new SituacaoDocumental(true, false, List.of(), List.of(), List.of()));
        lenient().when(candidaturaRepository.save(any(Candidatura.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(compatibilidade.calcular(any(), any(), any())).thenReturn(CompatibilidadeResponse.aCalcular());
        lenient().when(compatibilidade.elegibilidade(any(), any(), any()))
                .thenReturn(new Elegibilidade.Resultado(true, List.of()));
    }

    private CandidaturaResponse candidatar() {
        return servico.candidatar(5L, new CandidatarRequest("  Tenho interesse.  "), aluno);
    }

    @Test
    void candidataSeAVagaAberta() {
        CandidaturaResponse r = candidatar();

        assertThat(r.estado()).isEqualTo(EstadoCandidatura.SUBMETIDA);
        assertThat(r.mensagem()).isEqualTo("Tenho interesse.");
        assertThat(r.vaga().nomeEmpresa()).isEqualTo("Empresa 3");
        assertThat(r.observacoesInternas()).isNull();
    }

    @Test
    void vagaEmRascunhoLanca422() {
        vaga.setEstado(EstadoVaga.RASCUNHO);

        assertThatThrownBy(this::candidatar).isInstanceOf(RegraNegocioException.class)
                .hasMessage("A vaga não está aberta a candidaturas.");
    }

    @Test
    void vagaForaDoPrazoLanca422() {
        vaga.setDataLimiteCandidatura(LocalDate.now(LUANDA).minusDays(1));

        assertThatThrownBy(this::candidatar).isInstanceOf(RegraNegocioException.class)
                .hasMessage("A vaga não está aberta a candidaturas.");
    }

    @Test
    void vagaDeEmpresaInativaLanca422() {
        vaga.getEmpresa().setContaAtiva(false);

        assertThatThrownBy(this::candidatar).isInstanceOf(RegraNegocioException.class)
                .hasMessage("A vaga não está aberta a candidaturas.");
    }

    @Test
    void vagaComOsLugaresOcupadosLanca422() {
        // 2 lugares: uma oferta por responder e uma confirmação ocupam-nos.
        when(candidaturaRepository.countByVaga_IdAndEstadoIn(org.mockito.ArgumentMatchers.eq(5L), any())).thenReturn(2L);

        assertThatThrownBy(this::candidatar).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Esta vaga já não tem lugares disponíveis.");
    }

    @Test
    void vagaComDataLimiteHojeEstaAberta() {
        vaga.setDataLimiteCandidatura(LocalDate.now(LUANDA));

        assertThat(candidatar().estado()).isEqualTo(EstadoCandidatura.SUBMETIDA);
    }

    @Test
    void quemJaConfirmouNaoSeCandidata() {
        when(estagios.existsByEstudante_IdAndEstadoNot(10L, EstadoEstagio.INTERROMPIDO)).thenReturn(true);

        assertThatThrownBy(this::candidatar).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Já confirmou um estágio e não pode candidatar-se a outras vagas.");
    }

    @Test
    void estagioInterrompidoPermiteCandidatar() {
        when(estagios.existsByEstudante_IdAndEstadoNot(10L, EstadoEstagio.INTERROMPIDO)).thenReturn(false);

        assertThat(candidatar().estado()).isEqualTo(EstadoCandidatura.SUBMETIDA);
    }

    @Test
    void segundaCandidaturaAMesmaVagaDa409() {
        when(candidaturaRepository.existsByVaga_IdAndEstudante_Id(5L, 10L)).thenReturn(true);

        assertThatThrownBy(this::candidatar).isInstanceOf(RecursoDuplicadoException.class)
                .hasMessage("Já se candidatou a esta vaga.");
    }

    @Test
    void sextaCandidaturaAtivaLanca422() {
        when(candidaturaRepository.countByEstudante_IdAndEstadoIn(eq(10L), eq(EstadoCandidatura.ATIVOS)))
                .thenReturn(5L);

        assertThatThrownBy(this::candidatar).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Atingiu o limite de 5 candidaturas ativas.");
    }

    @Test
    void candidaturasTerminadasNaoContamParaOLimite() {
        when(candidaturaRepository.countByEstudante_IdAndEstadoIn(eq(10L), eq(EstadoCandidatura.ATIVOS)))
                .thenReturn(4L);

        candidatar();

        verify(candidaturaRepository).countByEstudante_IdAndEstadoIn(10L, EstadoCandidatura.ATIVOS);
    }

    @Test
    void documentacaoQueNaoPermiteLanca422() {
        when(documentacaoService.situacao(10L)).thenReturn(new SituacaoDocumental(false, false,
                List.of("Declaração de frequência"), List.of(), List.of("Declaração com notas")));

        assertThatThrownBy(this::candidatar).isInstanceOf(RegraNegocioException.class)
                .hasMessage("A sua documentação não permite candidatar-se: em falta: Declaração de frequência; "
                        + "rejeitados: Declaração com notas.");
    }

    @Test
    void candidatarGravaCompatibilidade() {
        when(compatibilidade.calcular(estudante, vaga, Leitor.EMPRESA)).thenReturn(new CompatibilidadeResponse(
                EstadoCompatibilidade.CALCULADA, 86, true, List.of(), null, List.of(), null, List.of(), null, 85.5));
        CandidaturaResponse r = candidatar();
        assertThat(r.compatibilidade()).isEqualByComparingTo("85.50");
    }

    @Test
    void candidatarComIaACalcularGravaNull() {
        ArgumentCaptor<Candidatura> guardada = ArgumentCaptor.forClass(Candidatura.class);
        candidatar();
        verify(candidaturaRepository).save(guardada.capture());
        assertThat(guardada.getValue().getCompatibilidade()).isNull();
    }

    @Test
    void comPedidoExternoDa422() {
        org.mockito.Mockito.doThrow(new RegraNegocioException("Tem um estágio externo em curso ou por aprovar."))
                .when(externo).exigirSemExterno(10L);
        assertThatThrownBy(this::candidatar).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Tem um estágio externo em curso ou por aprovar.");
    }

    @Test
    void candidatarPublicaEvento() {
        candidatar();

        verify(eventos).publishEvent(org.mockito.ArgumentMatchers.<Object>argThat(e -> e instanceof CandidaturaMudou m
                && m.estado() == EstadoCandidatura.SUBMETIDA && Long.valueOf(10L).equals(m.autorId())));
    }

    @Test
    void candidatarNaoElegivelDa422() {
        when(compatibilidade.elegibilidade(estudante, vaga, Leitor.ESTUDANTE)).thenReturn(new Elegibilidade.Resultado(
                false, List.of("A vaga exige o 5.º ano; indicou o 4.º.", "Indique o seu curso no perfil.")));

        assertThatThrownBy(this::candidatar).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não cumpre os requisitos obrigatórios: A vaga exige o 5.º ano; indicou o 4.º. "
                        + "Indique o seu curso no perfil.");
        org.mockito.Mockito.verify(candidaturaRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void candidatarElegivelGravaElegivelTrue() {
        candidatar();
        ArgumentCaptor<Candidatura> gravada = ArgumentCaptor.forClass(Candidatura.class);
        verify(candidaturaRepository).save(gravada.capture());
        assertThat(gravada.getValue().getElegivel()).isTrue();
    }
}
