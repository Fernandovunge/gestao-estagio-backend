package com.insutec.gestao_estagios.estagios.service;

import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.estagios.eventos.TarefaAtribuida;
import com.insutec.gestao_estagios.estagios.eventos.RegistoAvaliado;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.MotivoCurtoRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoTarefa;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.HistoricoTarefa;
import com.insutec.gestao_estagios.estagios.entity.Tarefa;
import com.insutec.gestao_estagios.estagios.repository.HistoricoTarefaRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.TarefaRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TarefaServiceTest {

    @Mock private AcessoEstagio acesso;
    @Mock private TarefaRepository tarefaRepository;
    @Mock private HistoricoTarefaRepository historicoRepository;
    @Mock private RegistoDiarioRepository registoRepository;
    @Mock private RegistoService registoService;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private ApplicationEventPublisher eventos;

    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final Authentication sup = autenticacao(20, "SUPERVISOR");
    private Estagio estagio;
    private Tarefa tarefa;
    private static final LocalDate PREVISTA = LocalDate.of(2026, 11, 13);
    private static final MotivoCurtoRequest MOTIVO = new MotivoCurtoRequest("Faltam os testes.");

    @BeforeEach
    void preparar() {
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        tarefa = new Tarefa();
        tarefa.setId(7L);
        tarefa.setEstagio(estagio);
        tarefa.setTitulo("Ecrã de login");
        tarefa.setDataPrevista(PREVISTA);
        tarefa.setEstado(EstadoTarefa.ABERTA);
        lenient().when(tarefaRepository.findById(7L)).thenReturn(Optional.of(tarefa));
        lenient().when(tarefaRepository.save(any(Tarefa.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(acesso.doAcompanhante(1L, sup)).thenReturn(estagio);
        lenient().when(acesso.paraLeitura(1L, aluno)).thenReturn(estagio);
        lenient().when(acesso.paraLeitura(1L, sup)).thenReturn(estagio);
        lenient().when(acesso.ehEstudante(estagio, aluno)).thenReturn(true);
        lenient().when(acesso.ehAcompanhante(estagio, sup)).thenReturn(true);
        lenient().when(usuarioAtual.usuario(aluno)).thenReturn(usuario(10, "a@x.ao", "ESTUDANTE"));
        lenient().when(usuarioAtual.usuario(sup)).thenReturn(usuario(20, "s@x.ao", "SUPERVISOR"));
    }

    private TarefaService em(String instante) {
        return new TarefaService(acesso, tarefaRepository, historicoRepository, registoRepository, registoService,
                usuarioAtual, new EstagiosProperties(), relogio(instante), eventos);
    }

    private static void falha(Runnable r, String mensagem) {
        assertThatThrownBy(r::run).isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
    }

    @Test
    void estudanteConcluiEFicaConcluidaLogo() {
        TarefaResponse r = em("2026-11-12T10:00:00Z").concluir(7L, aluno);

        assertThat(r.estado()).isEqualTo(EstadoTarefa.CONCLUIDA);
        assertThat(tarefa.isConclusaoPeloEstudante()).isTrue();
        assertThat(r.noPrazo()).isTrue();
        assertThat(r.podeReabrirAte()).isEqualTo(Instant.parse("2026-11-15T10:00:00Z"));
    }

    @Test
    void noPrazoAteAoFimDoDiaPrevistoEmLuanda() {
        em("2026-11-13T22:59:00Z").concluir(7L, aluno); // 23:59 em Luanda, dia 13
        assertThat(tarefa.getNoPrazo()).isTrue();

        tarefa.setEstado(EstadoTarefa.ABERTA);
        em("2026-11-13T23:00:00Z").concluir(7L, aluno); // 00:00 do dia 14
        assertThat(tarefa.getNoPrazo()).isFalse();
    }

    @Test
    void supervisorReabreDentroDe3Dias() {
        em("2026-11-12T10:00:00Z").concluir(7L, aluno);

        TarefaResponse r = em("2026-11-15T09:59:00Z").reabrir(7L, MOTIVO, sup);

        assertThat(r.estado()).isEqualTo(EstadoTarefa.ABERTA);
        assertThat(r.reaberturas()).isEqualTo(1);
        assertThat(r.concluidaEm()).isNull();
        assertThat(r.noPrazo()).isNull();
    }

    @Test
    void reabrirDepoisDe3DiasRecusado() {
        em("2026-11-12T10:00:00Z").concluir(7L, aluno);
        falha(() -> em("2026-11-15T10:00:00Z").reabrir(7L, MOTIVO, sup),
                "Só é possível reabrir tarefas concluídas pelo estudante há menos de 3 dias.");
    }

    @Test
    void concluidaPeloSupervisorNaoSeReabre() {
        TarefaResponse r = em("2026-11-12T10:00:00Z").concluir(7L, sup);
        assertThat(r.podeReabrirAte()).isNull();
        falha(() -> em("2026-11-12T11:00:00Z").reabrir(7L, MOTIVO, sup),
                "Só é possível reabrir tarefas concluídas pelo estudante há menos de 3 dias.");
    }

    @Test
    void reabertaEConcluidaDeNovoTemNovoPrazoEAcumulaReaberturas() {
        em("2026-11-12T10:00:00Z").concluir(7L, aluno);
        em("2026-11-13T10:00:00Z").reabrir(7L, MOTIVO, sup);
        em("2026-11-16T10:00:00Z").concluir(7L, aluno);
        assertThat(tarefa.getNoPrazo()).isFalse();

        em("2026-11-18T10:00:00Z").reabrir(7L, MOTIVO, sup);
        assertThat(tarefa.getReaberturas()).isEqualTo(2);
    }

    @Test
    void cancelarSoAberta() {
        em("2026-11-12T10:00:00Z").cancelar(7L, MOTIVO, sup);
        assertThat(tarefa.getEstado()).isEqualTo(EstadoTarefa.CANCELADA);
        assertThat(tarefa.getMotivoCancelamento()).isEqualTo("Faltam os testes.");
        falha(() -> em("2026-11-12T10:00:00Z").cancelar(7L, MOTIVO, sup), "A tarefa não está aberta.");
    }

    @Test
    void editarSoAberta() {
        TarefaRequest novo = new TarefaRequest("Ecrã de login v2", null, PREVISTA);
        em("2026-11-12T10:00:00Z").editar(7L, novo, sup);
        assertThat(tarefa.getTitulo()).isEqualTo("Ecrã de login v2");

        tarefa.setEstado(EstadoTarefa.CONCLUIDA);
        falha(() -> em("2026-11-12T10:00:00Z").editar(7L, novo, sup), "Só é possível alterar tarefas abertas.");
    }

    @Test
    void dataPrevistaNoPassadoRecusada() {
        falha(() -> em("2026-11-12T10:00:00Z").criar(1L, new TarefaRequest("Relatório", null,
                LocalDate.of(2026, 11, 11)), sup), "A data prevista não pode ser anterior a hoje.");
    }

    @Test
    void criaAberta() {
        TarefaResponse r = em("2026-11-12T10:00:00Z").criar(1L, new TarefaRequest("  Relatório  ", "Semanal",
                LocalDate.of(2026, 11, 12)), sup);
        assertThat(r.estado()).isEqualTo(EstadoTarefa.ABERTA);
        assertThat(r.titulo()).isEqualTo("Relatório");
    }

    @Test
    void estagioTerminadoRecusaCriarMasPermiteReabrir() {
        em("2026-11-12T10:00:00Z").concluir(7L, aluno);
        estagio.setEstado(EstadoEstagio.CONCLUIDO);

        falha(() -> em("2026-11-12T11:00:00Z").criar(1L, new TarefaRequest("Outra", null, PREVISTA), sup),
                "O estágio já terminou.");
        em("2026-11-12T11:00:00Z").reabrir(7L, MOTIVO, sup);
        assertThat(tarefa.getEstado()).isEqualTo(EstadoTarefa.ABERTA);

        // Reaberta depois do fim: ainda se pode fechar (senão ficava aberta para sempre).
        em("2026-11-12T12:00:00Z").concluir(7L, aluno);
        assertThat(tarefa.getEstado()).isEqualTo(EstadoTarefa.CONCLUIDA);
    }

    @Test
    void reabertaDepoisDoFimPodeSerCancelada() {
        em("2026-11-12T10:00:00Z").concluir(7L, aluno);
        estagio.setEstado(EstadoEstagio.INTERROMPIDO);
        em("2026-11-12T11:00:00Z").reabrir(7L, MOTIVO, sup);

        em("2026-11-12T12:00:00Z").cancelar(7L, MOTIVO, sup);
        assertThat(tarefa.getEstado()).isEqualTo(EstadoTarefa.CANCELADA);
    }

    @Test
    void tarefaNuncaReabertaNaoSeConcluiDepoisDoFim() {
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        falha(() -> em("2026-11-12T12:00:00Z").concluir(7L, aluno), "O estágio já terminou.");
    }

    @Test
    void outroEstudanteRecebe404() {
        Authentication outro = autenticacao(11, "ESTUDANTE");
        when(acesso.paraLeitura(1L, outro)).thenThrow(new RecursoNaoEncontradoException("Estágio não encontrado."));
        assertThatThrownBy(() -> em("2026-11-12T10:00:00Z").concluir(7L, outro))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Tarefa não encontrada.");
    }

    @Test
    void orientadorNaoConclui() {
        Authentication ori = autenticacao(30, "ORIENTADOR");
        when(acesso.paraLeitura(1L, ori)).thenReturn(estagio);
        assertThatThrownBy(() -> em("2026-11-12T10:00:00Z").concluir(7L, ori))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Tarefa não encontrada.");
    }

    @Test
    void historicoTemCadaAcao() {
        em("2026-11-12T10:00:00Z").concluir(7L, aluno);
        em("2026-11-12T11:00:00Z").reabrir(7L, MOTIVO, sup);
        em("2026-11-12T12:00:00Z").cancelar(7L, MOTIVO, sup);

        ArgumentCaptor<HistoricoTarefa> h = ArgumentCaptor.forClass(HistoricoTarefa.class);
        verify(historicoRepository, atLeastOnce()).save(h.capture());
        assertThat(h.getAllValues()).extracting(HistoricoTarefa::getEvento)
                .containsExactly("CONCLUIDA", "REABERTA", "CANCELADA");
        assertThat(h.getAllValues().get(1).getDetalhe()).isEqualTo("Faltam os testes.");
    }

    @Test
    void criarPublicaEvento() {
        when(usuarioAtual.usuario(sup)).thenReturn(usuario(20, "s@x.ao", "SUPERVISOR"));
        when(tarefaRepository.save(any(Tarefa.class))).thenAnswer(inv -> {
            Tarefa t = inv.getArgument(0);
            t.setId(8L);
            return t;
        });

        em("2026-11-12T10:00:00Z").criar(1L, new TarefaRequest("Testes", null, PREVISTA), sup);

        verify(eventos).publishEvent(new TarefaAtribuida(8L, false, 20L));
    }

    @Test
    void reabrirPublicaEvento() {
        em("2026-11-12T10:00:00Z").concluir(7L, aluno);

        em("2026-11-13T10:00:00Z").reabrir(7L, MOTIVO, sup);

        verify(eventos).publishEvent(new TarefaAtribuida(7L, true, 20L));
    }
}
