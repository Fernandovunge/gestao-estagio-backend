package com.insutec.gestao_estagios.estagios.service;

import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.estagios.eventos.TarefaAtribuida;
import com.insutec.gestao_estagios.estagios.eventos.RegistoAvaliado;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.DevolucaoRequest;
import com.insutec.gestao_estagios.estagios.dto.FaltaRequest;
import com.insutec.gestao_estagios.estagios.dto.LoteRegistosRequest;
import com.insutec.gestao_estagios.estagios.dto.LoteRequest;
import com.insutec.gestao_estagios.estagios.dto.RegistoRequest;
import com.insutec.gestao_estagios.estagios.dto.RegistoResponse;
import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.EstadoTarefa;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.entity.Tarefa;
import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.TarefaRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistoServiceTest {

    @Mock private ApplicationEventPublisher eventos;
    @Mock private AcessoEstagio acesso;
    @Mock private RegistoDiarioRepository registoRepository;
    @Mock private DiaEspecialRepository diaEspecialRepository;
    @Mock private TarefaRepository tarefaRepository;
    @Mock private UsuarioAtual usuarioAtual;

    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final Authentication sup = autenticacao(20, "SUPERVISOR");
    private Estagio estagio;

    private static final LocalDate DIA_10 = LocalDate.of(2026, 11, 10); // terça

    @BeforeEach
    void preparar() {
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        lenient().when(acesso.doEstudante(1L, aluno)).thenReturn(estagio);
        lenient().when(acesso.doAcompanhante(1L, sup)).thenReturn(estagio);
        lenient().when(acesso.paraLeitura(1L, aluno)).thenReturn(estagio);
        lenient().when(registoRepository.saveAndFlush(any(RegistoDiario.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(registoRepository.save(any(RegistoDiario.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(diaEspecialRepository.findByEstagio_IdAndData(anyLong(), any())).thenReturn(Optional.empty());
        lenient().when(registoRepository.findByEstagio_IdAndData(anyLong(), any())).thenReturn(Optional.empty());
        lenient().when(usuarioAtual.usuario(any())).thenReturn(usuario(20, "sup@x.ao", "SUPERVISOR"));
    }

    private RegistoService em(String instante) {
        return new RegistoService(acesso, registoRepository, diaEspecialRepository, tarefaRepository, usuarioAtual,
                new EstagiosProperties(), relogio(instante), eventos);
    }

    private static RegistoRequest pedido(LocalDate data, String horas, List<Long> tarefas) {
        return new RegistoRequest(data, "Implementei o serviço de login.", new BigDecimal(horas), tarefas);
    }

    private static void falha(Runnable r, Class<? extends RuntimeException> tipo, String mensagem) {
        assertThatThrownBy(r::run).isInstanceOf(tipo).hasMessage(mensagem);
    }

    private RegistoDiario registo(long id, LocalDate data, EstadoRegisto estado) {
        RegistoDiario r = new RegistoDiario();
        r.setId(id);
        r.setEstagio(estagio);
        r.setData(data);
        r.setAtividades("Trabalho feito no dia.");
        r.setHoras(new BigDecimal("8"));
        r.setEstado(estado);
        r.setNoPrazo(true);
        r.setSubmetidoEm(Instant.parse("2026-11-10T17:00:00Z"));
        lenient().when(registoRepository.findById(id)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void registaDiaDeTrabalhoDentroDoPrazo() {
        RegistoResponse r = em("2026-11-11T17:00:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno);

        assertThat(r.estado()).isEqualTo(EstadoRegisto.SUBMETIDO);
        assertThat(r.noPrazo()).isTrue();
        assertThat(r.diaDeTrabalho()).isTrue();
        assertThat(r.submetidoEm()).isEqualTo(Instant.parse("2026-11-11T17:00:00Z"));
    }

    @Test
    void limiteDoPrazoAMeiaNoiteDeLuanda() {
        em("2026-11-13T22:59:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno);
        falha(() -> em("2026-11-13T23:00:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno),
                RegraNegocioException.class, "O prazo para registar este dia terminou.");
    }

    @Test
    void diaFuturoRecusado() {
        falha(() -> em("2026-11-10T10:00:00Z").criar(1L, pedido(DIA_10.plusDays(1), "8", List.of()), aluno),
                RegraNegocioException.class, "Não é possível registar dias futuros.");
    }

    @Test
    void antesDoInicioEfetivoRecusado() {
        estagio.setInicioEfetivo(LocalDate.of(2026, 11, 5));
        falha(() -> em("2026-11-06T10:00:00Z").criar(1L, pedido(LocalDate.of(2026, 11, 4), "8", List.of()), aluno),
                RegraNegocioException.class, "A data está fora do período do estágio.");
    }

    @Test
    void depoisDoFimRecusado() {
        estagio.setDataFim(LocalDate.of(2026, 11, 9));
        falha(() -> em("2026-11-11T10:00:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno),
                RegraNegocioException.class, "A data está fora do período do estágio.");
    }

    @Test
    void sabadoAceiteComoExtra() {
        RegistoResponse r = em("2026-11-08T10:00:00Z").criar(1L, pedido(LocalDate.of(2026, 11, 7), "4", List.of()), aluno);
        assertThat(r.diaDeTrabalho()).isFalse();
    }

    @Test
    void diaEspecialRecusado() {
        DiaEspecial d = new DiaEspecial();
        d.setTipo(TipoDiaEspecial.FERIADO_DISPENSA);
        when(diaEspecialRepository.findByEstagio_IdAndData(1L, DIA_10)).thenReturn(Optional.of(d));
        falha(() -> em("2026-11-11T10:00:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno),
                RegraNegocioException.class, "Este dia está marcado como dia especial.");
    }

    @Test
    void dataRepetida409() {
        RegistoDiario existente = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        when(registoRepository.findByEstagio_IdAndData(1L, DIA_10)).thenReturn(Optional.of(existente));
        falha(() -> em("2026-11-11T10:00:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno),
                RecursoDuplicadoException.class, "Já existe um registo para este dia.");
    }

    @Test
    void horasNaoMultiplasDeMeiaHora() {
        falha(() -> em("2026-11-11T10:00:00Z").criar(1L, pedido(DIA_10, "7.3", List.of()), aluno),
                RegraNegocioException.class, "As horas devem ser em meias horas.");
        em("2026-11-11T10:00:00Z").criar(1L, pedido(DIA_10, "7.5", List.of()), aluno);
    }

    @Test
    void tarefaDeOutroEstagioRecusada() {
        Tarefa outra = new Tarefa();
        outra.setId(9L);
        outra.setEstagio(estagioEmCurso(2, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29)));
        outra.setEstado(EstadoTarefa.ABERTA);
        when(tarefaRepository.findAllById(List.of(9L))).thenReturn(List.of(outra));
        falha(() -> em("2026-11-11T10:00:00Z").criar(1L, pedido(DIA_10, "8", List.of(9L)), aluno),
                RegraNegocioException.class, "Só pode ligar tarefas abertas deste estágio.");
    }

    @Test
    void tarefaAbertaLigada() {
        Tarefa t = new Tarefa();
        t.setId(9L);
        t.setTitulo("Login");
        t.setEstagio(estagio);
        t.setEstado(EstadoTarefa.ABERTA);
        when(tarefaRepository.findAllById(List.of(9L))).thenReturn(List.of(t));

        RegistoResponse r = em("2026-11-11T10:00:00Z").criar(1L, pedido(DIA_10, "8", List.of(9L)), aluno);

        assertThat(r.tarefas()).extracting("id").containsExactly(9L);
    }

    @Test
    void estagioConcluidoAceitaUltimosDiasNoPrazo() {
        estagio.setDataFim(DIA_10);
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        em("2026-11-12T10:00:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno);
    }

    @Test
    void interrompidoRecusa() {
        estagio.setEstado(EstadoEstagio.INTERROMPIDO);
        falha(() -> em("2026-11-11T10:00:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno),
                RegraNegocioException.class, "O estágio não está em curso.");
    }

    @Test
    void editarDevolvidoVoltaASubmetido() {
        RegistoDiario r = registo(5, DIA_10, EstadoRegisto.DEVOLVIDO);
        r.setDevolvidoEm(Instant.parse("2026-11-11T10:00:00Z"));

        em("2026-11-14T09:59:00Z").editar(5L, pedido(DIA_10, "6", List.of()), aluno);

        assertThat(r.getEstado()).isEqualTo(EstadoRegisto.SUBMETIDO);
        assertThat(r.getHoras()).isEqualByComparingTo("6");
    }

    @Test
    void editarDevolvidoForaDoPrazoRecusado() {
        RegistoDiario r = registo(5, DIA_10, EstadoRegisto.DEVOLVIDO);
        r.setDevolvidoEm(Instant.parse("2026-11-11T10:00:00Z"));
        falha(() -> em("2026-11-14T10:00:00Z").editar(5L, pedido(DIA_10, "6", List.of()), aluno),
                RegraNegocioException.class, "O prazo para corrigir este registo terminou.");
    }

    @Test
    void editarMantemTarefaConcluidaLigada() {
        RegistoDiario r = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        Tarefa concluida = new Tarefa();
        concluida.setId(9L);
        concluida.setTitulo("Login");
        concluida.setEstagio(estagio);
        concluida.setEstado(EstadoTarefa.CONCLUIDA);
        r.getTarefas().add(concluida);

        em("2026-11-11T10:00:00Z").editar(5L, pedido(DIA_10, "6", List.of()), aluno);

        assertThat(r.getTarefas()).containsExactly(concluida);
    }

    @Test
    void validadoNaoSeEdita() {
        registo(5, DIA_10, EstadoRegisto.VALIDADO);
        falha(() -> em("2026-11-11T10:00:00Z").editar(5L, pedido(DIA_10, "6", List.of()), aluno),
                RegraNegocioException.class, "Um registo validado não pode ser alterado.");
    }

    @Test
    void validarEDevolver() {
        RegistoDiario a = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        RegistoDiario b = registo(6, DIA_10.plusDays(1), EstadoRegisto.SUBMETIDO);

        em("2026-11-12T10:00:00Z").validar(5L, sup);
        em("2026-11-12T10:00:00Z").devolver(6L, new DevolucaoRequest("Falta detalhe."), sup);

        assertThat(a.getEstado()).isEqualTo(EstadoRegisto.VALIDADO);
        assertThat(a.getValidadoEm()).isEqualTo(Instant.parse("2026-11-12T10:00:00Z"));
        assertThat(b.getEstado()).isEqualTo(EstadoRegisto.DEVOLVIDO);
        assertThat(b.getComentarioDevolucao()).isEqualTo("Falta detalhe.");
        falha(() -> em("2026-11-12T10:00:00Z").validar(5L, sup),
                RegraNegocioException.class, "Só é possível decidir registos submetidos.");
    }

    @Test
    void loteTudoOuNada() {
        RegistoDiario a = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        RegistoDiario b = registo(6, DIA_10.plusDays(1), EstadoRegisto.VALIDADO);
        when(registoRepository.findAllById(List.of(5L, 6L, 7L))).thenReturn(List.of(a, b));

        falha(() -> em("2026-11-12T10:00:00Z").validarLote(1L, new LoteRequest(List.of(5L, 6L, 7L)), sup),
                RegraNegocioException.class, "Alguns registos não podem ser validados: 6, 7.");
        assertThat(a.getEstado()).isEqualTo(EstadoRegisto.SUBMETIDO);

        when(registoRepository.findAllById(List.of(5L))).thenReturn(List.of(a));
        em("2026-11-12T10:00:00Z").validarLote(1L, new LoteRequest(List.of(5L)), sup);
        assertThat(a.getEstado()).isEqualTo(EstadoRegisto.VALIDADO);
    }

    @Test
    void supervisorValidaDepoisDeConcluido() {
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        RegistoDiario a = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        em("2026-12-12T10:00:00Z").validar(5L, sup);
        assertThat(a.getEstado()).isEqualTo(EstadoRegisto.VALIDADO);
    }

    @Test
    void outroSupervisorRecebe404() {
        registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        Authentication outro = autenticacao(21, "SUPERVISOR");
        when(acesso.doAcompanhante(1L, outro)).thenThrow(new RecursoNaoEncontradoException("Estágio não encontrado."));
        falha(() -> em("2026-11-12T10:00:00Z").validar(5L, outro),
                RecursoNaoEncontradoException.class, "Registo não encontrado.");
        verify(registoRepository, never()).save(any());
    }

    // ---- Fase 5A ----

    @Test
    void registoTardioParaHoje422() {
        falha(() -> em("2026-11-10T17:00:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno),
                RegraNegocioException.class, "Para hoje use a marcação de entrada e saída.");
    }

    @Test
    void registoTardioTemSemMarcacao() {
        RegistoResponse r = em("2026-11-11T10:00:00Z").criar(1L, pedido(DIA_10, "8", List.of()), aluno);
        assertThat(r.avisos()).containsExactly(com.insutec.gestao_estagios.estagios.entity.Aviso.SEM_MARCACAO);
    }

    @Test
    void marcarFaltaEmSubmetido() {
        RegistoDiario r = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        RegistoResponse resp = em("2026-11-11T10:00:00Z").marcarFalta(5L, new FaltaRequest("Não compareceu."), sup);
        assertThat(resp.estado()).isEqualTo(EstadoRegisto.FALTA);
        assertThat(r.getMotivoFalta()).isEqualTo("Não compareceu.");
    }

    @Test
    void marcarFaltaEmAberto() {
        RegistoDiario r = registo(5, DIA_10, EstadoRegisto.ABERTO);
        em("2026-11-11T10:00:00Z").marcarFalta(5L, new FaltaRequest("Não compareceu."), sup);
        assertThat(r.getEstado()).isEqualTo(EstadoRegisto.FALTA);
    }

    @Test
    void marcarFaltaEmValidado422() {
        registo(5, DIA_10, EstadoRegisto.VALIDADO);
        falha(() -> em("2026-11-11T10:00:00Z").marcarFalta(5L, new FaltaRequest("Não compareceu."), sup),
                RegraNegocioException.class, "Um registo validado não pode ser marcado como falta.");
    }

    @Test
    void marcarFaltaEmDevolvido422() {
        registo(5, DIA_10, EstadoRegisto.DEVOLVIDO);
        falha(() -> em("2026-11-11T10:00:00Z").marcarFalta(5L, new FaltaRequest("Não compareceu."), sup),
                RegraNegocioException.class, "Só é possível marcar falta em registos em aberto ou submetidos.");
    }

    @Test
    void faltaNaoSeEdita() {
        registo(5, DIA_10, EstadoRegisto.FALTA);
        falha(() -> em("2026-11-11T10:00:00Z").editar(5L, pedido(DIA_10, "6", List.of()), aluno),
                RegraNegocioException.class, "Um registo marcado como falta não pode ser alterado.");
    }

    @Test
    void abertoNaoSeEditaPeloPut() {
        registo(5, DIA_10, EstadoRegisto.ABERTO);
        falha(() -> em("2026-11-10T12:00:00Z").editar(5L, pedido(DIA_10, "6", List.of()), aluno),
                RegraNegocioException.class, "Feche o dia com a saída.");
    }

    private RegistoDiario comMarcacao(RegistoDiario r) {
        r.setEntradaEm(Instant.parse("2026-11-10T07:00:00Z"));
        r.setEntradaLatitude(-8.8150);
        r.setEntradaLongitude(13.2305);
        r.setEntradaDistanciaMetros(47);
        return r;
    }

    @Test
    void listarParaEstudanteSemCoordenadas() {
        RegistoDiario r = comMarcacao(registo(5, DIA_10, EstadoRegisto.SUBMETIDO));
        when(registoRepository.pesquisar(any(), any(), any(), any(), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(r)));

        var pagina = em("2026-11-11T10:00:00Z").listar(1L, null, null, null,
                org.springframework.data.domain.PageRequest.of(0, 20), aluno);

        assertThat(pagina.getContent().get(0).entrada()).isNull();
        assertThat(pagina.getContent().get(0).entradaEm()).isNotNull();
    }

    @Test
    void listarParaSupervisorComCoordenadas() {
        RegistoDiario r = comMarcacao(registo(5, DIA_10, EstadoRegisto.SUBMETIDO));
        when(acesso.paraLeitura(1L, sup)).thenReturn(estagio);
        when(acesso.ehAcompanhante(estagio, sup)).thenReturn(true);
        when(registoRepository.pesquisar(any(), any(), any(), any(), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(r)));

        var pagina = em("2026-11-11T10:00:00Z").listar(1L, null, null, null,
                org.springframework.data.domain.PageRequest.of(0, 20), sup);

        assertThat(pagina.getContent().get(0).entrada().distanciaMetros()).isEqualTo(47);
    }

    @Test
    void loteComAbertoFalha() {
        RegistoDiario a = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        RegistoDiario aberto = registo(6, DIA_10.plusDays(1), EstadoRegisto.ABERTO);
        when(registoRepository.findAllById(List.of(5L, 6L))).thenReturn(List.of(a, aberto));
        falha(() -> em("2026-11-12T10:00:00Z").validarLote(1L, new LoteRequest(List.of(5L, 6L)), sup),
                RegraNegocioException.class, "Alguns registos não podem ser validados: 6.");
    }

    @Test
    void editarRegistoMarcadoNaoMudaHoras() {
        RegistoDiario r = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        r.setEntradaEm(Instant.parse("2026-11-10T07:00:00Z"));
        r.setHoras(new BigDecimal("1.0"));

        em("2026-11-11T10:00:00Z").editar(5L, pedido(DIA_10, "12", List.of()), aluno);

        assertThat(r.getHoras()).isEqualByComparingTo("1.0");
        assertThat(r.getAtividades()).isEqualTo("Implementei o serviço de login.");
    }

    // ---------- fila "Por validar" e lote entre estágios ----------

    private Estagio outroEstagio(long id, String nome) {
        Estagio e = estagioEmCurso(id, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        e.getEstudante().getUsuario().setNomeCompleto(nome);
        return e;
    }

    @Test
    void porValidarDoSupervisorOrdenaPorDiaENome() {
        estagio.getEstudante().getUsuario().setNomeCompleto("Carla Mendes");
        Estagio b = outroEstagio(2, "Ana Silva");
        RegistoDiario r1 = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        RegistoDiario r2 = registo(6, DIA_10, EstadoRegisto.SUBMETIDO);
        r2.setEstagio(b);
        RegistoDiario r3 = registo(7, DIA_10.minusDays(1), EstadoRegisto.SUBMETIDO);
        when(usuarioAtual.id(sup)).thenReturn(20L);
        when(registoRepository.findByEstadoAndEstagio_Supervisor_IdOrderByDataAscIdAsc(EstadoRegisto.SUBMETIDO, 20L))
                .thenReturn(List.of(r3, r1, r2));

        var fila = em("2026-11-12T10:00:00Z").porValidar(sup);

        assertThat(fila).extracting(x -> x.registoId()).containsExactly(7L, 6L, 5L);
        assertThat(fila.get(1).estudante().nome()).isEqualTo("Ana Silva");
        assertThat(fila.get(1).estagioId()).isEqualTo(2L);
        verify(registoRepository, never()).findByEstadoAndEstagio_ExternoTrueAndEstagio_Orientador_IdOrderByDataAscIdAsc(any(), any());
    }

    @Test
    void porValidarDoOrientadorSoExternos() {
        Authentication ori = autenticacao(30, "ORIENTADOR");
        when(usuarioAtual.id(ori)).thenReturn(30L);
        when(registoRepository.findByEstadoAndEstagio_ExternoTrueAndEstagio_Orientador_IdOrderByDataAscIdAsc(EstadoRegisto.SUBMETIDO, 30L))
                .thenReturn(List.of());
        assertThat(em("2026-11-12T10:00:00Z").porValidar(ori)).isEmpty();
    }

    @Test
    void loteEntreEstagios() {
        Estagio b = outroEstagio(2, "Ana Silva");
        RegistoDiario a = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        RegistoDiario c = registo(6, DIA_10, EstadoRegisto.SUBMETIDO);
        c.setEstagio(b);
        when(registoRepository.findAllById(List.of(5L, 6L))).thenReturn(List.of(a, c));
        when(acesso.ehAcompanhante(any(Estagio.class), eq(sup))).thenReturn(true);

        var r = em("2026-11-12T10:00:00Z").validarEntreEstagios(new LoteRegistosRequest(List.of(5L, 6L)), sup);

        assertThat(r).hasSize(2);
        assertThat(a.getEstado()).isEqualTo(EstadoRegisto.VALIDADO);
        assertThat(c.getEstado()).isEqualTo(EstadoRegisto.VALIDADO);
    }

    @Test
    void loteComUmDecididoNaoValidaNenhum() {
        RegistoDiario a = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        RegistoDiario c = registo(6, DIA_10, EstadoRegisto.VALIDADO);
        when(registoRepository.findAllById(List.of(5L, 6L))).thenReturn(List.of(a, c));
        when(acesso.ehAcompanhante(any(Estagio.class), eq(sup))).thenReturn(true);

        falha(() -> em("2026-11-12T10:00:00Z").validarEntreEstagios(new LoteRegistosRequest(List.of(5L, 6L)), sup),
                RegraNegocioException.class, "Alguns registos não podem ser validados: 6.");
        assertThat(a.getEstado()).isEqualTo(EstadoRegisto.SUBMETIDO);
        verify(registoRepository, never()).save(any());
    }

    @Test
    void loteComRegistoDeOutroSupervisor() {
        Estagio alheio = outroEstagio(3, "Bruno Costa");
        RegistoDiario a = registo(5, DIA_10, EstadoRegisto.SUBMETIDO);
        RegistoDiario c = registo(6, DIA_10, EstadoRegisto.SUBMETIDO);
        c.setEstagio(alheio);
        when(registoRepository.findAllById(List.of(5L, 6L))).thenReturn(List.of(a, c));
        when(acesso.ehAcompanhante(estagio, sup)).thenReturn(true);
        when(acesso.ehAcompanhante(alheio, sup)).thenReturn(false);

        falha(() -> em("2026-11-12T10:00:00Z").validarEntreEstagios(new LoteRegistosRequest(List.of(5L, 6L)), sup),
                RegraNegocioException.class, "Alguns registos não podem ser validados: 6.");
        assertThat(a.getEstado()).isEqualTo(EstadoRegisto.SUBMETIDO);
    }

    @Test
    void devolverPublicaEvento() {
        registo(6, DIA_10, EstadoRegisto.SUBMETIDO);

        em("2026-11-12T10:00:00Z").devolver(6L, new DevolucaoRequest("Falta detalhe."), sup);

        verify(eventos).publishEvent(new RegistoAvaliado(6L, false, 20L));
    }

    @Test
    void marcarFaltaPublicaEvento() {
        registo(5, DIA_10, EstadoRegisto.SUBMETIDO);

        em("2026-11-11T10:00:00Z").marcarFalta(5L, new FaltaRequest("Não compareceu."), sup);

        verify(eventos).publishEvent(new RegistoAvaliado(5L, true, 20L));
    }
}
