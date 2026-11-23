package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.HorarioRequest;
import com.insutec.gestao_estagios.estagios.dto.LocalRequest;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.estagios.dto.DataFimRequest;
import com.insutec.gestao_estagios.estagios.dto.OrientadorRequest;
import com.insutec.gestao_estagios.estagios.dto.PreparacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.SupervisorRequest;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.supervisores.entity.Supervisor;
import com.insutec.gestao_estagios.supervisores.repository.SupervisorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.*;
import static java.time.DayOfWeek.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EstagioServicePreparacaoTest {

    @Mock private AcessoEstagio acesso;
    @Mock private SupervisorRepository supervisorRepository;
    @Mock private OrientadorRepository orientadorRepository;
    @Mock private HistoricoEstagios historico;
    @Mock private ConsultaEstagioService consulta;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private PlanoEstagioService planoEstagio;

    private EstagioService servico;
    private final Authentication rh = autenticacao(40, "EMPRESA");
    private final Authentication coord = autenticacao(50, "INSTITUICAO");
    private final Usuario autorRh = usuario(40, "rh@x.ao", "EMPRESA");
    private Estagio estagio;
    private Supervisor sup;

    private static final LocalDate INICIO = LocalDate.of(2026, 11, 2);
    private static final LocalDate FIM = LocalDate.of(2027, 1, 29);

    @BeforeEach
    void preparar() {
        // hoje = 2026-10-29 em Luanda; confirmado em 2026-10-20
        servico = new EstagioService(acesso, supervisorRepository, orientadorRepository, historico, consulta,
                usuarioAtual, new PreparacaoEstagio(new EstagiosProperties(), new AvaliacaoProperties()), planoEstagio,
                org.mockito.Mockito.mock(RecalculoPrazos.class), relogio("2026-10-29T10:00:00Z"));
        estagio = estagio(1);
        sup = supervisor(20, estagio.getEmpresa());
        lenient().when(acesso.daEmpresa(1L, rh)).thenReturn(estagio);
        lenient().when(acesso.daCoordenacao(1L, coord)).thenReturn(estagio);
        lenient().when(usuarioAtual.usuario(any())).thenReturn(autorRh);
        lenient().when(supervisorRepository.findByIdAndEmpresa_Id(20L, 3L)).thenReturn(Optional.of(sup));
    }

    private static final LocalRequest LOCAL = new LocalRequest(-8.8147, 13.2302, null);

    private PreparacaoRequest pedido(Long supervisorId, LocalDate inicio, LocalDate fim, List<DayOfWeek> dias) {
        return new PreparacaoRequest(supervisorId, inicio, fim, dias, LocalTime.of(8, 0), LocalTime.of(17, 0), null,
                Modalidade.PRESENCIAL, null, LOCAL);
    }

    private PreparacaoRequest comHorario(LocalTime entrada, LocalTime saida, LocalDate fim) {
        return new PreparacaoRequest(20L, INICIO, fim, SEG_SEX, entrada, saida, 60, Modalidade.PRESENCIAL, null, LOCAL);
    }

    private PreparacaoRequest comModalidade(Modalidade m, List<DayOfWeek> presenciais, LocalRequest local) {
        return new PreparacaoRequest(20L, INICIO, FIM, SEG_SEX, LocalTime.of(8, 0), LocalTime.of(17, 0), 60, m,
                presenciais, local);
    }

    private static final List<DayOfWeek> SEG_SEX = List.of(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY);

    private void falha(Runnable r, String mensagem) {
        assertThatThrownBy(r::run).isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
    }

    @Test
    void preparaComDadosValidos() {
        servico.preparar(1L, pedido(20L, INICIO, FIM, List.of(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)), rh);

        assertThat(estagio.getSupervisor()).isSameAs(sup);
        assertThat(estagio.getDataInicio()).isEqualTo(INICIO);
        assertThat(estagio.getDataFim()).isEqualTo(FIM);
        assertThat(estagio.getHorasSemanais()).isEqualByComparingTo("40");
        assertThat(estagio.getHoraEntrada()).isEqualTo(LocalTime.of(8, 0));
        assertThat(estagio.getPausaMinutos()).isEqualTo(60);
        assertThat(estagio.getModalidade()).isEqualTo(Modalidade.PRESENCIAL);
        assertThat(estagio.getLocal().raioMetros()).isEqualTo(300);
        assertThat(estagio.getDiasTrabalho()).isEqualTo(EnumSet.range(MONDAY, FRIDAY));
        verify(historico).registar(estagio, EventoEstagio.PREPARADO, OrigemEstagio.EMPRESA, autorRh, null);
    }

    @Test
    void primeiraDefinicaoDeDatasAplicaOPlanoBaseDaVaga() {
        estagio.setDataInicio(null);
        estagio.setDataFim(null);

        servico.preparar(1L, pedido(20L, INICIO, FIM, SEG_SEX), rh);

        verify(planoEstagio).aplicarPlanoBaseSePossivel(estagio, autorRh);
    }

    @Test
    void novaPreparacaoComDatasJaDefinidasNaoAplica() {
        estagio.setDataInicio(INICIO);
        estagio.setDataFim(FIM);

        servico.preparar(1L, pedido(20L, INICIO, FIM.plusDays(7), SEG_SEX), rh);

        org.mockito.Mockito.verifyNoInteractions(planoEstagio);
    }

    @Test
    void supervisorDeOutraEmpresaRecusado() {
        when(supervisorRepository.findByIdAndEmpresa_Id(99L, 3L)).thenReturn(Optional.empty());
        falha(() -> servico.preparar(1L, pedido(99L, INICIO, FIM, List.of(MONDAY)), rh),
                "O supervisor tem de ser um supervisor ativo da sua empresa.");
    }

    @Test
    void supervisorInativoRecusado() {
        sup.getUsuario().setContaAtiva(false);
        falha(() -> servico.preparar(1L, pedido(20L, INICIO, FIM, List.of(MONDAY)), rh),
                "O supervisor tem de ser um supervisor ativo da sua empresa.");
    }

    @Test
    void fimAntesDoInicio() {
        falha(() -> servico.preparar(1L, pedido(20L, INICIO, INICIO, List.of(MONDAY)), rh),
                "A data de fim tem de ser depois da data de início.");
    }

    @Test
    void maisDe12Meses() {
        LocalDate inicio = LocalDate.of(2026, 11, 1);
        falha(() -> servico.preparar(1L, pedido(20L, inicio, LocalDate.of(2027, 11, 2), List.of(MONDAY)), rh),
                "O estágio não pode durar mais de 12 meses.");
        servico.preparar(1L, pedido(20L, inicio, LocalDate.of(2027, 11, 1), List.of(MONDAY)), rh);
        assertThat(estagio.getDataFim()).isEqualTo(LocalDate.of(2027, 11, 1));
    }

    @Test
    void inicioAntesDaConfirmacao() {
        falha(() -> servico.preparar(1L, pedido(20L, LocalDate.of(2026, 10, 19), FIM, List.of(MONDAY)), rh),
                "A data de início não pode ser anterior à confirmação da candidatura.");
    }

    @Test
    void diasRepetidos() {
        falha(() -> servico.preparar(1L, pedido(20L, INICIO, FIM, List.of(MONDAY, MONDAY)), rh),
                "Os dias de trabalho não podem repetir-se.");
    }

    @Test
    void prepararEmCursoRecusado() {
        estagio.setEstado(EstadoEstagio.EM_CURSO);
        falha(() -> servico.preparar(1L, pedido(20L, INICIO, FIM, List.of(MONDAY)), rh),
                "Só é possível preparar um estágio em preparação.");
    }

    @Test
    void trocarSupervisorSoEmCurso() {
        falha(() -> servico.trocarSupervisor(1L, new SupervisorRequest(20L), rh),
                "Esta alteração não é possível no estado atual do estágio.");

        estagio.setEstado(EstadoEstagio.EM_CURSO);
        estagio.setSupervisor(supervisor(21, estagio.getEmpresa()));
        servico.trocarSupervisor(1L, new SupervisorRequest(20L), rh);

        assertThat(estagio.getSupervisor()).isSameAs(sup);
        verify(historico).registar(estagio, EventoEstagio.SUPERVISOR_TROCADO, OrigemEstagio.EMPRESA, autorRh,
                "Utilizador 21 → Utilizador 20");
    }

    @Test
    void dataFimNoPassadoRecusada() {
        Estagio emCurso = estagioEmCurso(1, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31));
        when(acesso.daEmpresa(1L, rh)).thenReturn(emCurso);

        falha(() -> servico.mudarDataFim(1L, new DataFimRequest(LocalDate.of(2026, 10, 28)), rh),
                "A data de fim não pode ser anterior a hoje.");

        servico.mudarDataFim(1L, new DataFimRequest(LocalDate.of(2027, 1, 31)), rh);
        verify(historico).registar(emCurso, EventoEstagio.DATA_FIM_ALTERADA, OrigemEstagio.EMPRESA, autorRh,
                "2026-12-31 → 2027-01-31");
    }

    @Test
    void orientadorDeOutraInstituicao() {
        when(orientadorRepository.findByIdAndUsuario_Instituicao_Id(31L, 1L)).thenReturn(Optional.empty());
        falha(() -> servico.atribuirOrientador(1L, new OrientadorRequest(31L), coord),
                "O orientador tem de ser um orientador ativo da instituição do estudante.");
    }

    @Test
    void orientadorAtribuido() {
        var ori = orientador(30, INSUTEC);
        when(orientadorRepository.findByIdAndUsuario_Instituicao_Id(30L, 1L)).thenReturn(Optional.of(ori));

        servico.atribuirOrientador(1L, new OrientadorRequest(30L), coord);

        assertThat(estagio.getOrientador()).isSameAs(ori);
        verify(historico).registar(estagio, EventoEstagio.ORIENTADOR_ATRIBUIDO, OrigemEstagio.COORDENACAO,
                autorRh, "Utilizador 30");
    }

    @Test
    void orientadorEmEstadoFinalRecusado() {
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        falha(() -> servico.atribuirOrientador(1L, new OrientadorRequest(30L), coord),
                "Esta alteração não é possível no estado atual do estágio.");
    }

    @Test
    void saidaAntesDaEntrada() {
        falha(() -> servico.preparar(1L, comHorario(LocalTime.of(17, 0), LocalTime.of(8, 0), FIM), rh),
                "A hora de saída tem de ser depois da hora de entrada.");
    }

    @Test
    void horasSemanaisForaDos4a60() {
        falha(() -> servico.preparar(1L, comHorario(LocalTime.of(8, 0), LocalTime.of(8, 30), FIM), rh),
                "O horário dá 2,5 horas semanais; deve estar entre 4 e 60.");
    }

    @Test
    void menosDe80HorasPrevistas() {
        // segunda 2 a sexta 6 de novembro, 8 h por dia → 40 h
        falha(() -> servico.preparar(1L, comHorario(LocalTime.of(8, 0), LocalTime.of(17, 0), LocalDate.of(2026, 11, 6)), rh),
                "O estágio prevê 40 horas; o mínimo é 80.");
    }

    @Test
    void presencialSemLocal422() {
        falha(() -> servico.preparar(1L, comModalidade(Modalidade.PRESENCIAL, null, null), rh),
                "O local do estágio é obrigatório para estágios presenciais ou híbridos.");
    }

    @Test
    void remotoSemLocalAceite() {
        servico.preparar(1L, comModalidade(Modalidade.REMOTO, null, null), rh);
        assertThat(estagio.getModalidade()).isEqualTo(Modalidade.REMOTO);
        assertThat(estagio.getLocal()).isNull();
    }

    @Test
    void hibridoSemDiasPresenciais() {
        falha(() -> servico.preparar(1L, comModalidade(Modalidade.HIBRIDO, List.of(), LOCAL), rh),
                "Indique os dias presenciais do estágio híbrido.");
    }

    @Test
    void diasPresenciaisForaDosDeTrabalho() {
        falha(() -> servico.preparar(1L, comModalidade(Modalidade.HIBRIDO, List.of(MONDAY, SATURDAY), LOCAL), rh),
                "Os dias presenciais têm de ser dias de trabalho.");
        servico.preparar(1L, comModalidade(Modalidade.HIBRIDO, List.of(MONDAY, WEDNESDAY), LOCAL), rh);
        assertThat(estagio.getDiasPresenciais()).containsExactlyInAnyOrder(MONDAY, WEDNESDAY);
    }

    @Test
    void alterarHorarioEmCursoPeloSupervisorFicaNoHistorico() {
        Estagio emCurso = estagioEmCurso(1, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31));
        Authentication sup20 = autenticacao(20, "SUPERVISOR");
        when(acesso.daEmpresaOuSupervisor(1L, sup20)).thenReturn(emCurso);
        when(acesso.ehSupervisor(emCurso, sup20)).thenReturn(true);

        servico.alterarHorario(1L, new HorarioRequest(LocalTime.of(7, 30), LocalTime.of(16, 30), 60), sup20);

        assertThat(emCurso.getHoraEntrada()).isEqualTo(LocalTime.of(7, 30));
        assertThat(emCurso.getHorasSemanais()).isEqualByComparingTo("40");
        verify(historico).registar(emCurso, EventoEstagio.HORARIO_ALTERADO, OrigemEstagio.SUPERVISOR, autorRh,
                "08:00–17:00 → 07:30–16:30");
    }

    @Test
    void alterarHorarioEmPreparacao422() {
        when(acesso.daEmpresaOuSupervisor(1L, rh)).thenReturn(estagio);
        falha(() -> servico.alterarHorario(1L, new HorarioRequest(LocalTime.of(7, 30), LocalTime.of(16, 30), 60), rh),
                "Esta alteração não é possível no estado atual do estágio.");
    }

    private final Authentication ori = com.insutec.gestao_estagios.apoio.Fabrica.autenticacao(30, "ORIENTADOR");

    private com.insutec.gestao_estagios.estagios.entity.Estagio externo() {
        var e = com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioExterno(2);
        lenient().when(acesso.doOrientador(2L, ori)).thenReturn(e);
        return e;
    }

    private static com.insutec.gestao_estagios.estagios.dto.AcompanhamentoRequest acompanhamento(
            java.util.List<java.time.DayOfWeek> dias, String inicio, String fim) {
        return new com.insutec.gestao_estagios.estagios.dto.AcompanhamentoRequest(dias,
                java.time.LocalTime.parse(inicio), java.time.LocalTime.parse(fim));
    }

    @Test
    void confirmarHorarioDoExterno() {
        var e = externo();
        servico.confirmarHorario(2L, null, ori);
        assertThat(e.getHorarioConfirmadoEm()).isNotNull();
    }

    @Test
    void confirmarHorarioComCorrecaoAplicaOHorario() {
        var e = externo();
        servico.confirmarHorario(2L, new com.insutec.gestao_estagios.estagios.dto.HorarioEstagio(
                java.time.LocalDate.of(2027, 2, 1), java.time.LocalDate.of(2027, 4, 30),
                java.util.List.of(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.TUESDAY, java.time.DayOfWeek.WEDNESDAY),
                java.time.LocalTime.of(8, 0), java.time.LocalTime.of(16, 0), 60,
                com.insutec.gestao_estagios.estagios.entity.Modalidade.REMOTO, null, null), ori);
        assertThat(e.getHoraEntrada()).isEqualTo(java.time.LocalTime.of(8, 0));
        assertThat(e.getDiasTrabalho()).hasSize(3);
        assertThat(e.getHorarioConfirmadoEm()).isNotNull();
    }

    @Test
    void confirmarHorarioNumEstagioNormalDa404() {
        when(acesso.doOrientador(1L, ori)).thenReturn(estagio);
        assertThatThrownBy(() -> servico.confirmarHorario(1L, null, ori))
                .isInstanceOf(com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException.class);
    }

    @Test
    void acompanhamentoNaFronteiraAceite() {
        var e = externo();
        servico.definirAcompanhamento(2L, acompanhamento(java.util.List.of(java.time.DayOfWeek.WEDNESDAY, java.time.DayOfWeek.MONDAY), "17:00", "18:00"), ori);
        assertThat(e.getAcompanhamento()).isEqualTo("MONDAY,WEDNESDAY 17:00-18:00");
    }

    @Test
    void acompanhamentoFicaNoHistorico() {
        var e = externo();
        servico.definirAcompanhamento(2L, acompanhamento(java.util.List.of(java.time.DayOfWeek.SATURDAY), "10:00", "11:00"), ori);
        verify(historico).registar(eq(e), eq(EventoEstagio.ACOMPANHAMENTO_DEFINIDO), eq(OrigemEstagio.ORIENTADOR), any(),
                eq("SATURDAY 10:00-11:00"));
    }

    @Test
    void acompanhamentoComDiaNuloFalhaNaValidacao() {
        java.util.List<java.time.DayOfWeek> dias = new java.util.ArrayList<>();
        dias.add(null);
        var r = new com.insutec.gestao_estagios.estagios.dto.AcompanhamentoRequest(dias, java.time.LocalTime.of(10, 0), java.time.LocalTime.of(11, 0));
        try (var fabrica = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertThat(fabrica.getValidator().validate(r)).extracting(jakarta.validation.ConstraintViolation::getMessage)
                    .contains("Os dias de acompanhamento não podem estar vazios.");
        }
    }

    @Test
    void acompanhamentoSobrepostoDa422() {
        externo();
        assertThatThrownBy(() -> servico.definirAcompanhamento(2L, acompanhamento(java.util.List.of(java.time.DayOfWeek.MONDAY), "16:59", "18:00"), ori))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O acompanhamento não pode coincidir com o horário na empresa.");
    }

    @Test
    void acompanhamentoNumDiaSemTrabalhoAceite() {
        var e = externo();
        servico.definirAcompanhamento(2L, acompanhamento(java.util.List.of(java.time.DayOfWeek.SATURDAY), "10:00", "11:00"), ori);
        assertThat(e.getAcompanhamento()).isEqualTo("SATURDAY 10:00-11:00");
    }

    @Test
    void acompanhamentoComFimAntesDoInicioDa422() {
        externo();
        assertThatThrownBy(() -> servico.definirAcompanhamento(2L, acompanhamento(java.util.List.of(java.time.DayOfWeek.SATURDAY), "11:00", "10:00"), ori))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O fim do acompanhamento tem de ser depois do início.");
    }

    @Test
    void alterarHorarioQueChocaComOAcompanhamentoDa422() {
        var e = externo();
        e.setEstado(com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_CURSO);
        e.setAcompanhamento("MONDAY 17:00-18:00");
        when(acesso.daEmpresaOuSupervisor(2L, ori)).thenReturn(e);
        assertThatThrownBy(() -> servico.alterarHorario(2L, new HorarioRequest(LocalTime.of(9, 0), LocalTime.of(18, 0), 60), ori))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O acompanhamento não pode coincidir com o horário na empresa.");
    }

    @Test
    void confirmarComCorrecaoQueChocaComOAcompanhamentoDa422() {
        var e = externo();
        e.setAcompanhamento("MONDAY 17:00-18:00");
        assertThatThrownBy(() -> servico.confirmarHorario(2L, new com.insutec.gestao_estagios.estagios.dto.HorarioEstagio(
                java.time.LocalDate.of(2027, 2, 1), java.time.LocalDate.of(2027, 4, 30),
                java.util.List.of(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.TUESDAY, java.time.DayOfWeek.WEDNESDAY),
                java.time.LocalTime.of(10, 0), java.time.LocalTime.of(18, 0), 60,
                com.insutec.gestao_estagios.estagios.entity.Modalidade.REMOTO, null, null), ori))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O acompanhamento não pode coincidir com o horário na empresa.");
    }

    @Test
    void orientadorMudaADataDeFimDoExterno() {
        var e = externo();
        e.setEstado(com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_CURSO);
        e.setDataInicio(java.time.LocalDate.of(2026, 10, 1));
        servico.mudarDataFim(2L, new com.insutec.gestao_estagios.estagios.dto.DataFimRequest(java.time.LocalDate.of(2027, 1, 15)), ori);
        assertThat(e.getDataFim()).isEqualTo(java.time.LocalDate.of(2027, 1, 15));
    }
}
