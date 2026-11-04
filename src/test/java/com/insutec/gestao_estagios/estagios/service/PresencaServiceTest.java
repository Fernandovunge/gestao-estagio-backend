package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.MarcacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.PresencaHojeResponse;
import com.insutec.gestao_estagios.estagios.dto.RegistoResponse;
import com.insutec.gestao_estagios.estagios.dto.SaidaManualRequest;
import com.insutec.gestao_estagios.estagios.dto.SaidaRequest;
import com.insutec.gestao_estagios.estagios.entity.Aviso;
import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.TarefaRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PresencaServiceTest {

    @Mock private AcessoEstagio acesso;
    @Mock private RegistoDiarioRepository registoRepository;
    @Mock private DiaEspecialRepository diaRepository;
    @Mock private TarefaRepository tarefaRepository;
    @Mock private UsuarioAtual usuarioAtual;

    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private Estagio estagio;
    private static final LocalDate TERCA = LocalDate.of(2026, 11, 10);
    private static final MarcacaoRequest NO_LOCAL = new MarcacaoRequest(-8.8147, 13.2302, 10.0);

    @BeforeEach
    void preparar() {
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        lenient().when(acesso.doEstudante(1L, aluno)).thenReturn(estagio);
        lenient().when(acesso.paraLeitura(1L, aluno)).thenReturn(estagio);
        lenient().when(diaRepository.findByEstagio_IdAndData(anyLong(), any())).thenReturn(Optional.empty());
        lenient().when(registoRepository.findByEstagio_IdAndData(anyLong(), any())).thenReturn(Optional.empty());
        lenient().when(registoRepository.saveAndFlush(any(RegistoDiario.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(registoRepository.save(any(RegistoDiario.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private PresencaService em(String instante) {
        EstagiosProperties props = new EstagiosProperties();
        var clock = relogio(instante);
        RegistoService registos = new RegistoService(acesso, registoRepository, diaRepository, tarefaRepository,
                usuarioAtual, props, clock, org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class));
        return new PresencaService(acesso, registoRepository, diaRepository, registos, props, clock);
    }

    private RegistoDiario aberto(LocalDate dia, Instant entrada) {
        RegistoDiario r = new RegistoDiario();
        r.setId(5L);
        r.setEstagio(estagio);
        r.setData(dia);
        r.setEstado(EstadoRegisto.ABERTO);
        r.setEntradaEm(entrada);
        r.setSubmetidoEm(entrada);
        r.setNoPrazo(true);
        r.setHoraEntradaPrevista(LocalTime.of(8, 0));
        r.setHoraSaidaPrevista(LocalTime.of(17, 0));
        r.setPausaMinutos(60);
        return r;
    }

    private static void falha(Runnable r, String mensagem) {
        assertThatThrownBy(r::run).isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
    }

    @Test
    void entradaCriaAbertoComHorarioCopiado() {
        // 07:02 UTC = 08:02 em Luanda
        RegistoResponse r = em("2026-11-10T07:02:00Z").entrada(1L, NO_LOCAL, aluno);

        assertThat(r.estado()).isEqualTo(EstadoRegisto.ABERTO);
        assertThat(r.data()).isEqualTo(TERCA);
        assertThat(r.entradaEm()).isEqualTo(Instant.parse("2026-11-10T07:02:00Z"));
        assertThat(r.horaEntradaPrevista()).isEqualTo(LocalTime.of(8, 0));
        assertThat(r.avisos()).isEmpty();
        assertThat(r.entrada()).isNull(); // o estudante não vê as coordenadas
    }

    @Test
    void segundaEntrada409() {
        RegistoDiario existente = aberto(TERCA, Instant.parse("2026-11-10T07:00:00Z"));
        when(registoRepository.findByEstagio_IdAndData(1L, TERCA)).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> em("2026-11-10T08:00:00Z").entrada(1L, NO_LOCAL, aluno))
                .isInstanceOf(RecursoDuplicadoException.class).hasMessage("Já marcou a entrada hoje.");
    }

    @Test
    void entradaEmDiaEspecial422() {
        when(diaRepository.findByEstagio_IdAndData(1L, TERCA)).thenReturn(Optional.of(new DiaEspecial()));
        falha(() -> em("2026-11-10T07:00:00Z").entrada(1L, NO_LOCAL, aluno), "Hoje está marcado como dia especial.");
    }

    @Test
    void entradaForaDoPeriodo422() {
        estagio.setDataFim(LocalDate.of(2026, 11, 9));
        falha(() -> em("2026-11-10T07:00:00Z").entrada(1L, NO_LOCAL, aluno),
                "Hoje não está dentro do período do estágio.");
    }

    @Test
    void entradaComEstagioNaoEmCurso422() {
        estagio.setEstado(com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.CONCLUIDO);
        falha(() -> em("2026-11-10T07:00:00Z").entrada(1L, NO_LOCAL, aluno), "O estágio não está em curso.");
    }

    @Test
    void saidaFechaComHorasEAtividades() {
        RegistoDiario r = aberto(TERCA, Instant.parse("2026-11-10T07:02:00Z")); // 08:02 Luanda
        when(registoRepository.findByEstagio_IdAndData(1L, TERCA)).thenReturn(Optional.of(r));

        RegistoResponse resp = em("2026-11-10T16:05:00Z") // 17:05 Luanda
                .saida(1L, new SaidaRequest("Implementei o ecrã de login.", List.of(), -8.8147, 13.2302, 10.0), aluno);

        assertThat(resp.estado()).isEqualTo(EstadoRegisto.SUBMETIDO);
        assertThat(resp.horas()).isEqualByComparingTo("8.0");
        assertThat(resp.atividades()).isEqualTo("Implementei o ecrã de login.");
        assertThat(resp.noPrazo()).isTrue();
        assertThat(resp.avisos()).isEmpty();
    }

    @Test
    void saidaSemEntrada422() {
        falha(() -> em("2026-11-10T16:00:00Z")
                        .saida(1L, new SaidaRequest("Trabalho do dia feito.", List.of(), null, null, null), aluno),
                "Ainda não marcou a entrada hoje.");
    }

    @Test
    void saidaNoDiaSeguinte422EFicaAberto() {
        RegistoDiario r = aberto(TERCA, Instant.parse("2026-11-10T22:50:00Z")); // 23:50 Luanda
        lenient().when(registoRepository.findByEstagio_IdAndData(1L, TERCA)).thenReturn(Optional.of(r));

        falha(() -> em("2026-11-10T23:10:00Z") // 00:10 do dia 11 em Luanda
                        .saida(1L, new SaidaRequest("Trabalho do dia feito.", List.of(), null, null, null), aluno),
                "Ainda não marcou a entrada hoje.");
        assertThat(r.getEstado()).isEqualTo(EstadoRegisto.ABERTO);
    }

    @Test
    void saidaMenosDeMeiaHora422() {
        RegistoDiario r = aberto(TERCA, Instant.parse("2026-11-10T07:00:00Z"));
        when(registoRepository.findByEstagio_IdAndData(1L, TERCA)).thenReturn(Optional.of(r));
        falha(() -> em("2026-11-10T07:20:00Z")
                        .saida(1L, new SaidaRequest("Trabalho do dia feito.", List.of(), null, null, null), aluno),
                "Esteve menos de meia hora; não é possível fechar o dia.");
    }

    @Test
    void saidaManualDentroDoPrazoMarcaSaidaManual() {
        RegistoDiario r = aberto(TERCA, Instant.parse("2026-11-10T07:00:00Z"));
        when(registoRepository.findById(5L)).thenReturn(Optional.of(r));

        RegistoResponse resp = em("2026-11-12T10:00:00Z")
                .saidaManual(5L, new SaidaManualRequest(LocalTime.of(17, 0), "Esqueci-me de marcar a saída.", List.of()), aluno);

        assertThat(resp.estado()).isEqualTo(EstadoRegisto.SUBMETIDO);
        assertThat(resp.horas()).isEqualByComparingTo("8.0");
        assertThat(resp.avisos()).contains(Aviso.SAIDA_MANUAL);
    }

    @Test
    void saidaManualForaDoPrazo422() {
        RegistoDiario r = aberto(TERCA, Instant.parse("2026-11-10T07:00:00Z"));
        when(registoRepository.findById(5L)).thenReturn(Optional.of(r));
        falha(() -> em("2026-11-14T10:00:00Z")
                        .saidaManual(5L, new SaidaManualRequest(LocalTime.of(17, 0), "Esqueci-me de marcar.", List.of()), aluno),
                "O prazo para registar este dia terminou.");
    }

    @Test
    void saidaManualAntesDaEntrada422() {
        RegistoDiario r = aberto(TERCA, Instant.parse("2026-11-10T07:00:00Z")); // 08:00 Luanda
        when(registoRepository.findById(5L)).thenReturn(Optional.of(r));
        falha(() -> em("2026-11-11T10:00:00Z")
                        .saidaManual(5L, new SaidaManualRequest(LocalTime.of(7, 0), "Esqueci-me de marcar.", List.of()), aluno),
                "A hora de saída tem de ser depois da entrada.");
    }

    @Test
    void hojeMostraORegistoAberto() {
        RegistoDiario r = aberto(TERCA, Instant.parse("2026-11-10T07:00:00Z"));
        when(registoRepository.findByEstagio_IdAndData(1L, TERCA)).thenReturn(Optional.of(r));

        PresencaHojeResponse h = em("2026-11-10T09:00:00Z").hoje(1L, aluno);

        assertThat(h.data()).isEqualTo(TERCA);
        assertThat(h.diaDeTrabalho()).isTrue();
        assertThat(h.diaEspecial()).isFalse();
        assertThat(h.registo().estado()).isEqualTo(EstadoRegisto.ABERTO);
    }

    @Test
    void saidaManualNoFuturo422() {
        RegistoDiario r = aberto(TERCA, Instant.parse("2026-11-10T08:00:00Z")); // 09:00 Luanda
        when(registoRepository.findById(5L)).thenReturn(Optional.of(r));
        falha(() -> em("2026-11-10T08:05:00Z") // 09:05 Luanda
                        .saidaManual(5L, new SaidaManualRequest(LocalTime.of(17, 0), "Saída declarada antes.", List.of()), aluno),
                "A hora de saída não pode ser no futuro.");
    }

    @Test
    void remotoNaoGuardaCoordenadas() {
        estagio.setModalidade(com.insutec.gestao_estagios.estagios.entity.Modalidade.REMOTO);
        org.mockito.ArgumentCaptor<RegistoDiario> captor = org.mockito.ArgumentCaptor.forClass(RegistoDiario.class);

        em("2026-11-10T07:02:00Z").entrada(1L, NO_LOCAL, aluno);

        org.mockito.Mockito.verify(registoRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getEntradaLatitude()).isNull();
        assertThat(captor.getValue().getEntradaDistanciaMetros()).isNull();
    }

    @Test
    void hibridoDiaNaoPresencialNaoGuardaCoordenadasNaSaida() {
        estagio.setModalidade(com.insutec.gestao_estagios.estagios.entity.Modalidade.HIBRIDO);
        estagio.setDiasPresenciais(java.util.EnumSet.of(java.time.DayOfWeek.MONDAY));
        RegistoDiario r = aberto(TERCA, Instant.parse("2026-11-10T07:00:00Z"));
        when(registoRepository.findByEstagio_IdAndData(1L, TERCA)).thenReturn(Optional.of(r));

        em("2026-11-10T16:00:00Z").saida(1L, new SaidaRequest("Trabalho remoto do dia.", List.of(), -8.8, 13.2, 10.0), aluno);

        assertThat(r.getSaidaLatitude()).isNull();
        assertThat(r.getSaidaDistanciaMetros()).isNull();
    }
}
