package com.insutec.gestao_estagios.candidaturas.service;

import static org.mockito.Mockito.mock;
import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.candidaturas.CandidaturasProperties;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.service.CriacaoEstagio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.candidaturas.service.Cenario.*;
import com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CandidaturaServiceRespostasTest {

    @Mock private ApplicationEventPublisher eventos;
    @Mock private CandidaturaRepository candidaturaRepository;
    @Mock private VagaRepository vagaRepository;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;
    @Mock private EncerramentoCandidaturas encerramento;
    @Mock private EstagioRepository estagios;
    @Mock private CriacaoEstagio criacaoEstagio;
    @Mock private EstagioExternoAtivo externo;

    private CandidaturaService servico;
    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private Vaga vaga;
    private Candidatura candidatura;

    private static final EnumSet<EstadoCandidatura> CONFIRMADAS = EnumSet.of(EstadoCandidatura.CONFIRMADA);

    @BeforeEach
    void preparar() {
        UsuarioAtual usuarioAtual = new UsuarioAtual(usuarioRepository);
        AcessoCandidatura acesso = new AcessoCandidatura(candidaturaRepository, empresaAtual, usuarioAtual, contaService);
        servico = new CandidaturaService(candidaturaRepository, vagaRepository, null, null,
                new CandidaturasProperties(), new CandidaturaMapper(mock(EstagioRepository.class)), acesso, encerramento, null,
                estagios, criacaoEstagio, externo, eventos);
        vaga = vaga(5, empresa(3), 2);
        candidatura = candidatura(1, vaga, estudante(10), EstadoCandidatura.APROVADA);
        candidatura.setPrazoResposta(Instant.now().plusSeconds(3600));
        lenient().when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(candidatura));
        lenient().when(vagaRepository.findByIdParaAtualizar(5L)).thenReturn(Optional.of(vaga));
        lenient().when(candidaturaRepository.save(any(Candidatura.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void confirmarCriaEstagio() {
        when(candidaturaRepository.countByVaga_IdAndEstadoIn(5L, CONFIRMADAS)).thenReturn(0L, 1L);

        servico.confirmar(1L, aluno);

        verify(criacaoEstagio).criar(candidatura);
        assertThat(candidatura.getEstado()).isEqualTo(EstadoCandidatura.CONFIRMADA);
    }

    @Test
    void confirmarBloqueiaAVagaERetiraAsOutrasAtivas() {
        when(candidaturaRepository.countByVaga_IdAndEstadoIn(5L, CONFIRMADAS)).thenReturn(0L, 1L);

        assertThat(servico.confirmar(1L, aluno).estado()).isEqualTo(EstadoCandidatura.CONFIRMADA);

        verify(vagaRepository).findByIdParaAtualizar(5L);
        verify(encerramento).retirarOutras(candidatura);
    }

    @Test
    void confirmarComLugaresLivresNaoEncerraVaga() {
        when(candidaturaRepository.countByVaga_IdAndEstadoIn(5L, CONFIRMADAS)).thenReturn(0L, 1L);

        servico.confirmar(1L, aluno);

        assertThat(vaga.getEstado()).isEqualTo(EstadoVaga.PUBLICADA);
        verify(encerramento, never()).encerrarAtivasDaVaga(anyLong(), anyString());
    }

    @Test
    void confirmarUltimoLugarEncerraVagaECandidaturasRestantes() {
        when(candidaturaRepository.countByVaga_IdAndEstadoIn(5L, CONFIRMADAS)).thenReturn(1L, 2L);

        servico.confirmar(1L, aluno);

        assertThat(vaga.getEstado()).isEqualTo(EstadoVaga.ENCERRADA);
        verify(encerramento).encerrarAtivasDaVaga(5L, "Encerrada automaticamente: a vaga foi preenchida.");
    }

    @Test
    void confirmarComVagaJaCheiaLanca422() {
        when(candidaturaRepository.countByVaga_IdAndEstadoIn(5L, CONFIRMADAS)).thenReturn(2L);

        assertThatThrownBy(() -> servico.confirmar(1L, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A vaga já foi preenchida.");
        verify(encerramento).encerrarEmNovaTransacao(1L, "Encerrada automaticamente: a vaga foi preenchida.");
    }

    @Test
    void confirmarDepoisDoPrazoExpiraELanca422() {
        candidatura.setPrazoResposta(Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> servico.confirmar(1L, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O prazo para responder a esta oferta terminou.");
        verify(encerramento).expirarEmNovaTransacao(1L);
        assertThat(candidatura.getEstado()).isEqualTo(EstadoCandidatura.APROVADA);
    }

    @Test
    void recusarOferta() {
        assertThat(servico.recusar(1L, aluno).estado()).isEqualTo(EstadoCandidatura.RECUSADA);
    }

    @Test
    void desistirDeSubmetida() {
        candidatura = candidatura(1, vaga, estudante(10), EstadoCandidatura.SUBMETIDA);
        when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(candidatura));

        assertThat(servico.desistir(1L, aluno).estado()).isEqualTo(EstadoCandidatura.DESISTIU);
    }

    @Test
    void desistirDeAprovadaLanca422() {
        assertThatThrownBy(() -> servico.desistir(1L, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não é possível desistir de uma candidatura no estado APROVADA.");
    }

    @Test
    void estudanteDeOutraCandidaturaRecebe404() {
        assertThatThrownBy(() -> servico.confirmar(1L, autenticacao(99, "ESTUDANTE")))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void confirmarComPedidoExternoDa422() {
        org.mockito.Mockito.doThrow(new RegraNegocioException("Tem um estágio externo em curso ou por aprovar."))
                .when(externo).exigirSemExterno(10L);
        assertThatThrownBy(() -> servico.confirmar(1L, aluno)).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Tem um estágio externo em curso ou por aprovar.");
        verify(criacaoEstagio, org.mockito.Mockito.never()).criar(any());
    }

    @Test
    void confirmarPublicaEvento() {
        servico.confirmar(1L, aluno);

        verify(eventos).publishEvent(new CandidaturaMudou(1L, EstadoCandidatura.CONFIRMADA, 10L));
    }

    @Test
    void recusarPublicaEvento() {
        servico.recusar(1L, aluno);

        verify(eventos).publishEvent(new CandidaturaMudou(1L, EstadoCandidatura.RECUSADA, 10L));
    }

    @Test
    void desistirPublicaEvento() {
        candidatura = candidatura(1, vaga, estudante(10), EstadoCandidatura.SUBMETIDA);
        when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(candidatura));

        servico.desistir(1L, aluno);

        verify(eventos).publishEvent(new CandidaturaMudou(1L, EstadoCandidatura.DESISTIU, 10L));
    }
}
