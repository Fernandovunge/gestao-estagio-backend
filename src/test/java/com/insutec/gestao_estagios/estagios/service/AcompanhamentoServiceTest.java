package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.repository.PedidoInterrupcaoRepository;
import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioExterno;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioPronto;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcompanhamentoServiceTest {

    @Mock private EstagioRepository estagios;
    @Mock private RegistoDiarioRepository registos;
    @Mock private DiaEspecialRepository dias;
    @Mock private AtividadeRepository atividades;
    @Mock private AvaliacaoRepository avaliacoes;
    @Mock private RelatorioEstagioRepository relatorios;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository fichas;
    @Mock private PedidoInterrupcaoRepository pedidos;
    @Mock private com.insutec.gestao_estagios.empresas.service.EmpresaAtual empresaAtual;

    private AcompanhamentoService servico;
    private final Authentication orientador = autenticacao(30, "ORIENTADOR");
    private final Authentication supervisor = autenticacao(40, "SUPERVISOR");
    private final com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties propsAvaliacao = new com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties();
    private final List<RegistoDiario> lista = new ArrayList<>();
    // hoje = quarta 3 fev. 2027 (Luanda)
    private static final LocalDate INICIO = LocalDate.of(2027, 1, 4);

    @BeforeEach
    void preparar() {
        servico = new AcompanhamentoService(estagios, registos, dias, atividades, avaliacoes, relatorios, fichas, pedidos, usuarioAtual,
                empresaAtual, new EstagiosProperties(), propsAvaliacao, relogio("2027-02-03T10:00:00Z"));
        lenient().when(pedidos.findByEstagio_IdInAndEstado(anyCollection(), any())).thenReturn(List.of());
        lenient().when(usuarioAtual.id(orientador)).thenReturn(30L);
        lenient().when(usuarioAtual.id(supervisor)).thenReturn(40L);
        lenient().when(fichas.findByAvaliacao_IdIn(anyCollection())).thenReturn(List.of());
        lenient().when(registos.findByEstagio_IdIn(anyCollection())).thenReturn(lista);
        lenient().when(dias.findByEstagio_IdIn(anyCollection())).thenReturn(List.of());
        lenient().when(atividades.findByEstagio_IdIn(anyCollection())).thenReturn(List.of());
        lenient().when(avaliacoes.findByEstagio_IdIn(anyCollection())).thenReturn(List.of());
        lenient().when(relatorios.findByAvaliacao_IdInAndTipo(anyCollection(), any())).thenReturn(List.of());
    }

    private void comEstagios(Estagio... e) {
        when(estagios.findByOrientador_IdOrderByDataInicio(30L)).thenReturn(List.of(e));
    }

    /** Validados de 4 a 22 jan. em dias de trabalho, horas por dia. */
    private void validados(Estagio e, LocalDate de, LocalDate ate, String horas) {
        for (LocalDate d = de; !d.isAfter(ate); d = d.plusDays(1)) {
            if (d.getDayOfWeek().getValue() <= 5) lista.add(registo(e, d, EstadoRegisto.VALIDADO, horas));
        }
    }

    private static RegistoDiario registo(Estagio e, LocalDate data, EstadoRegisto estado, String horas) {
        RegistoDiario r = new RegistoDiario();
        r.setEstagio(e);
        r.setData(data);
        r.setEstado(estado);
        r.setHoras(new BigDecimal(horas));
        r.setNoPrazo(true);
        r.setSubmetidoEm(java.time.Instant.parse("2027-02-01T10:00:00Z"));
        return r;
    }

    private static Estagio externoEmCurso(long id) {
        Estagio e = estagioExterno(id);
        e.setEstado(EstadoEstagio.EM_CURSO);
        e.setDataInicio(INICIO);
        e.setInicioEfetivo(INICIO);
        e.setHorasSemanais(new BigDecimal("40"));
        return e;
    }

    @Test
    void itemDoExternoComRegistosSubmetidos() {
        Estagio e = externoEmCurso(1);
        comEstagios(e);
        lista.add(registo(e, LocalDate.of(2027, 2, 1), EstadoRegisto.SUBMETIDO, "8"));
        lista.add(registo(e, LocalDate.of(2027, 2, 2), EstadoRegisto.SUBMETIDO, "8"));

        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);

        assertThat(a.externo()).isTrue();
        assertThat(a.registosPorValidar()).isEqualTo(2);
        // Em curso, o horário já não está "por confirmar" (só em preparação).
        assertThat(a.horarioPorConfirmar()).isFalse();
        assertThat(a.estudante().id()).isEqualTo(10L);
    }

    @Test
    void normalNaoContaPorValidar() {
        Estagio e = estagioEmCurso(2, INICIO, LocalDate.of(2027, 4, 30));
        comEstagios(e);
        lista.add(registo(e, LocalDate.of(2027, 2, 2), EstadoRegisto.SUBMETIDO, "8"));
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.registosPorValidar()).isZero();
        assertThat(a.horarioPorConfirmar()).isFalse();
    }

    @Test
    void emRiscoPorHoras() {
        Estagio e = estagioEmCurso(3, INICIO, LocalDate.of(2027, 4, 30));
        comEstagios(e);
        // 4 a 8 jan. validados a 8 h = 40 h; esperado até hoje ≈ 177 h
        validados(e, INICIO, LocalDate.of(2027, 1, 8), "8");
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.horasValidadas()).isEqualByComparingTo("40");
        assertThat(a.horasEsperadas()).isGreaterThan(new BigDecimal("150"));
        assertThat(a.emRisco()).isTrue();
        assertThat(a.motivoRisco()).isEqualTo("HORAS");
    }

    @Test
    void emRiscoPorAssiduidade() {
        Estagio e = estagioEmCurso(4, INICIO, LocalDate.of(2027, 4, 30));
        comEstagios(e);
        // Validados a 12 h em quase todos os dias (horas acima do esperado), mas com 5 dias em falta.
        validados(e, LocalDate.of(2027, 1, 11), LocalDate.of(2027, 2, 2), "12");
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.assiduidade()).isLessThan(85.0);
        assertThat(a.emRisco()).isTrue();
        assertThat(a.motivoRisco()).isEqualTo("ASSIDUIDADE");
    }

    @Test
    void emRiscoPorAtividadesNaoEntreguesOuRejeitadas() {
        Estagio e = estagioEmCurso(5, INICIO, LocalDate.of(2027, 4, 30));
        comEstagios(e);
        validados(e, INICIO, LocalDate.of(2027, 3, 31), "8");
        when(atividades.findByEstagio_IdIn(anyCollection())).thenReturn(List.of(
                atividade(e, com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.NAO_ENTREGUE),
                atividade(e, com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.REJEITADA),
                atividade(e, com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.VALIDADA)));

        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);

        assertThat(a.emRisco()).isTrue();
        assertThat(a.motivoRisco()).isEqualTo("ATIVIDADES");
    }

    @Test
    void umaSoAtividadeEmFaltaNaoEhRisco() {
        Estagio e = estagioEmCurso(6, INICIO, LocalDate.of(2027, 4, 30));
        comEstagios(e);
        validados(e, INICIO, LocalDate.of(2027, 3, 31), "8");
        when(atividades.findByEstagio_IdIn(anyCollection())).thenReturn(List.of(
                atividade(e, com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.NAO_ENTREGUE)));

        assertThat(servico.listar(false, orientador).get(0).emRisco()).isFalse();
    }

    private static com.insutec.gestao_estagios.estagios.entity.Atividade atividade(
            Estagio e, com.insutec.gestao_estagios.estagios.entity.EstadoAtividade estado) {
        var a = new com.insutec.gestao_estagios.estagios.entity.Atividade();
        a.setEstagio(e);
        a.setEstado(estado);
        a.setPrazo(LocalDate.of(2027, 1, 15));
        return a;
    }

    @Test
    void emPreparacaoNuncaEmRisco() {
        Estagio e = estagioPronto(5, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 5, 28));
        comEstagios(e);
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.estado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
        assertThat(a.emRisco()).isFalse();
        assertThat(a.motivoRisco()).isNull();
        assertThat(a.horasPrevistas()).isGreaterThan(BigDecimal.ZERO);
    }

    @Test
    void semHorasSemanaisNaoFalha() {
        Estagio e = estagioPronto(6, null, null);
        e.setHorasSemanais(null);
        comEstagios(e);
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.horasPrevistas()).isEqualByComparingTo("0");
        assertThat(a.horasEsperadas()).isEqualByComparingTo("0");
    }

    @Test
    void relatorioEntregueComAvaliacaoAberta() {
        Estagio e = estagioEmCurso(7, INICIO, LocalDate.of(2027, 1, 29));
        e.setEstado(EstadoEstagio.CONCLUIDO);
        comEstagios(e);
        Avaliacao av = new Avaliacao();
        av.setId(70L);
        av.setEstagio(e);
        av.setEstado(EstadoAvaliacao.EM_CURSO);
        when(avaliacoes.findByEstagio_IdIn(anyCollection())).thenReturn(List.of(av));
        RelatorioEstagio r = new RelatorioEstagio();
        r.setAvaliacao(av);
        r.setTipo(TipoRelatorio.FINAL);
        when(relatorios.findByAvaliacao_IdInAndTipo(anyCollection(), any())).thenReturn(List.of(r));

        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.relatorioEntregue()).isTrue();
        assertThat(a.avaliacaoEstado()).isEqualTo(EstadoAvaliacao.EM_CURSO);
        assertThat(a.emRisco()).isFalse();
    }

    @Test
    void porOmissaoSemFechadasNemInterrompidasETodosTraz() {
        Estagio interrompido = estagioEmCurso(8, INICIO, LocalDate.of(2027, 4, 30));
        interrompido.setEstado(EstadoEstagio.INTERROMPIDO);
        Estagio fechado = estagioEmCurso(9, INICIO, LocalDate.of(2027, 1, 29));
        fechado.setEstado(EstadoEstagio.CONCLUIDO);
        Estagio ativo = estagioEmCurso(10, INICIO, LocalDate.of(2027, 4, 30));
        Avaliacao av = new Avaliacao();
        av.setId(90L);
        av.setEstagio(fechado);
        av.setEstado(EstadoAvaliacao.FECHADA);
        when(avaliacoes.findByEstagio_IdIn(anyCollection())).thenReturn(List.of(av));
        when(estagios.findByOrientador_IdOrderByDataInicio(30L)).thenReturn(List.of(interrompido, fechado, ativo));

        assertThat(servico.listar(false, orientador)).extracting(AcompanhamentoResponse::estagioId).containsExactly(10L);
        assertThat(servico.listar(true, orientador)).extracting(AcompanhamentoResponse::estagioId).containsExactly(8L, 9L, 10L);
    }

    @Test
    void umaConsultaPorTabela() {
        comEstagios(estagioEmCurso(11, INICIO, LocalDate.of(2027, 4, 30)), externoEmCurso(12), estagioEmCurso(13, INICIO, LocalDate.of(2027, 4, 30)));
        servico.listar(false, orientador);
        verify(registos, times(1)).findByEstagio_IdIn(anyCollection());
        verify(dias, times(1)).findByEstagio_IdIn(anyCollection());
        verify(atividades, times(1)).findByEstagio_IdIn(anyCollection());
    }

    @Test
    void semEstagiosDevolveListaVazia() {
        when(estagios.findByOrientador_IdOrderByDataInicio(30L)).thenReturn(List.of());
        assertThat(servico.listar(false, orientador)).isEmpty();
    }

    // ---------- supervisor ----------

    private Avaliacao avaliacao(Estagio e, long id, EstadoAvaliacao estado) {
        Avaliacao av = new Avaliacao();
        av.setId(id);
        av.setEstagio(e);
        av.setEstado(estado);
        return av;
    }

    private com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa ficha(Avaliacao av, boolean submetida) {
        var f = new com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa();
        f.setAvaliacao(av);
        if (submetida) f.setSubmetidaEm(java.time.Instant.parse("2027-02-01T10:00:00Z"));
        return f;
    }

    @Test
    void supervisorVeOsSeus() {
        when(estagios.findBySupervisor_IdOrderByDataInicio(40L)).thenReturn(List.of(estagioEmCurso(20, INICIO, LocalDate.of(2027, 4, 30))));
        assertThat(servico.listar(false, supervisor)).extracting(AcompanhamentoResponse::estagioId).containsExactly(20L);
        verify(estagios, never()).findByOrientador_IdOrderByDataInicio(any());
    }

    @Test
    void supervisorContaPorValidarNoNormal() {
        Estagio e = estagioEmCurso(21, INICIO, LocalDate.of(2027, 4, 30));
        when(estagios.findBySupervisor_IdOrderByDataInicio(40L)).thenReturn(List.of(e));
        lista.add(registo(e, LocalDate.of(2027, 2, 1), EstadoRegisto.SUBMETIDO, "8"));
        lista.add(registo(e, LocalDate.of(2027, 2, 2), EstadoRegisto.SUBMETIDO, "8"));
        assertThat(servico.listar(false, supervisor).get(0).registosPorValidar()).isEqualTo(2);
    }

    @Test
    void supervisorContaAtividadesPorValidar() {
        Estagio e = estagioEmCurso(23, INICIO, LocalDate.of(2027, 4, 30));
        when(estagios.findBySupervisor_IdOrderByDataInicio(40L)).thenReturn(List.of(e));
        when(atividades.findByEstagio_IdIn(anyCollection())).thenReturn(List.of(
                atividade(e, com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.SUBMETIDA),
                atividade(e, com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.SUBMETIDA),
                atividade(e, com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.VALIDADA)));
        assertThat(servico.listar(false, supervisor).get(0).atividadesPorValidar()).isEqualTo(2);
    }

    @Test
    void orientadorContinuaSoNoExterno() {
        Estagio e = estagioEmCurso(22, INICIO, LocalDate.of(2027, 4, 30));
        comEstagios(e);
        lista.add(registo(e, LocalDate.of(2027, 2, 1), EstadoRegisto.SUBMETIDO, "8"));
        assertThat(servico.listar(false, orientador).get(0).registosPorValidar()).isZero();
    }

    @Test
    void fichaSubmetidaEPrazo() {
        LocalDate fim = LocalDate.of(2027, 1, 29);
        Estagio semAv = estagioEmCurso(23, INICIO, LocalDate.of(2027, 4, 30));
        Estagio porSubmeter = estagioEmCurso(24, INICIO, fim);
        porSubmeter.setEstado(EstadoEstagio.CONCLUIDO);
        Estagio submetida = estagioEmCurso(25, INICIO, fim);
        submetida.setEstado(EstadoEstagio.CONCLUIDO);
        Avaliacao a24 = avaliacao(porSubmeter, 240, EstadoAvaliacao.EM_CURSO);
        Avaliacao a25 = avaliacao(submetida, 250, EstadoAvaliacao.EM_CURSO);
        when(avaliacoes.findByEstagio_IdIn(anyCollection())).thenReturn(List.of(a24, a25));
        when(fichas.findByAvaliacao_IdIn(anyCollection())).thenReturn(List.of(ficha(a24, false), ficha(a25, true)));
        when(estagios.findBySupervisor_IdOrderByDataInicio(40L)).thenReturn(List.of(semAv, porSubmeter, submetida));

        var r = servico.listar(true, supervisor);
        assertThat(r.get(0).fichaSubmetida()).isNull();
        assertThat(r.get(1).fichaSubmetida()).isFalse();
        assertThat(r.get(2).fichaSubmetida()).isTrue();
        assertThat(r.get(1).prazoFicha()).isEqualTo(com.insutec.gestao_estagios.avaliacao.service.Prazos.ficha(fim, propsAvaliacao));
        verify(fichas, times(1)).findByAvaliacao_IdIn(anyCollection());
    }

    @Test
    void supervisorEscondeFichaSubmetida() {
        Estagio feito = estagioEmCurso(26, INICIO, LocalDate.of(2027, 1, 29));
        feito.setEstado(EstadoEstagio.CONCLUIDO);
        Estagio porFazer = estagioEmCurso(27, INICIO, LocalDate.of(2027, 1, 29));
        porFazer.setEstado(EstadoEstagio.CONCLUIDO);
        Avaliacao a26 = avaliacao(feito, 260, EstadoAvaliacao.EM_CURSO);
        Avaliacao a27 = avaliacao(porFazer, 270, EstadoAvaliacao.EM_CURSO);
        when(avaliacoes.findByEstagio_IdIn(anyCollection())).thenReturn(List.of(a26, a27));
        when(fichas.findByAvaliacao_IdIn(anyCollection())).thenReturn(List.of(ficha(a26, true), ficha(a27, false)));
        when(estagios.findBySupervisor_IdOrderByDataInicio(40L)).thenReturn(List.of(feito, porFazer));

        assertThat(servico.listar(false, supervisor)).extracting(AcompanhamentoResponse::estagioId).containsExactly(27L);
        assertThat(servico.listar(true, supervisor)).extracting(AcompanhamentoResponse::estagioId).containsExactly(26L, 27L);
    }

    @Test
    void horarioPorConfirmarSoEmPreparacao() {
        Estagio prep = estagioExterno(28);
        Estagio curso = externoEmCurso(29);
        comEstagios(prep, curso);
        var r = servico.listar(false, orientador);
        assertThat(r.get(0).horarioPorConfirmar()).isTrue();
        assertThat(r.get(1).horarioPorConfirmar()).isFalse();
    }

    // ---------- empresa ----------

    private final Authentication rh = autenticacao(60, "EMPRESA");

    private void daEmpresa(Estagio... e) {
        lenient().when(empresaAtual.obter(rh)).thenReturn(com.insutec.gestao_estagios.estagios.CenarioEstagio.empresa(3));
        when(estagios.findByEmpresa_IdAndExternoFalseOrderByDataInicio(3L)).thenReturn(List.of(e));
    }

    @Test
    void empresaVeOsSeusSemExternos() {
        daEmpresa(estagioEmCurso(50, INICIO, LocalDate.of(2027, 4, 30)));
        assertThat(servico.listar(false, rh)).extracting(AcompanhamentoResponse::estagioId).containsExactly(50L);
        verify(estagios, never()).findByOrientador_IdOrderByDataInicio(any());
        verify(estagios, never()).findBySupervisor_IdOrderByDataInicio(any());
    }

    @Test
    void empresaPorOmissaoSoPreparacaoECurso() {
        Estagio prep = estagioPronto(51, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 5, 28));
        Estagio curso = estagioEmCurso(52, INICIO, LocalDate.of(2027, 4, 30));
        Estagio fim = estagioEmCurso(53, INICIO, LocalDate.of(2027, 1, 29));
        fim.setEstado(EstadoEstagio.CONCLUIDO);
        Estagio parado = estagioEmCurso(54, INICIO, LocalDate.of(2027, 4, 30));
        parado.setEstado(EstadoEstagio.INTERROMPIDO);
        daEmpresa(prep, curso, fim, parado);
        assertThat(servico.listar(false, rh)).extracting(AcompanhamentoResponse::estagioId).containsExactly(51L, 52L);
        assertThat(servico.listar(true, rh)).extracting(AcompanhamentoResponse::estagioId).containsExactly(51L, 52L, 53L, 54L);
    }

    @Test
    void pendenciasSoEmPreparacaoESupervisorNoItem() {
        Estagio novo = com.insutec.gestao_estagios.estagios.CenarioEstagio.estagio(55);
        Estagio curso = estagioEmCurso(56, INICIO, LocalDate.of(2027, 4, 30));
        daEmpresa(novo, curso);
        var r = servico.listar(false, rh);
        assertThat(r.get(0).pendencias()).contains("Falta o supervisor.", "Falta o local do estágio.");
        assertThat(r.get(0).supervisor()).isNull();
        assertThat(r.get(1).pendencias()).isEmpty();
        assertThat(r.get(1).supervisor().nome()).isEqualTo(curso.getSupervisor().getUsuario().getNomeCompleto());
    }

    @Test
    void interrupcaoPedidaEmComUmaConsulta() {
        Estagio e = estagioEmCurso(57, INICIO, LocalDate.of(2027, 4, 30));
        daEmpresa(e);
        var p = new com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao();
        p.setEstagio(e);
        p.setEstado(com.insutec.gestao_estagios.estagios.entity.EstadoPedido.ABERTO);
        p.setCriadoEm(java.time.Instant.parse("2027-02-01T10:00:00Z"));
        when(pedidos.findByEstagio_IdInAndEstado(anyCollection(), eq(com.insutec.gestao_estagios.estagios.entity.EstadoPedido.ABERTO))).thenReturn(List.of(p));
        assertThat(servico.listar(false, rh).get(0).interrupcaoPedidaEm()).isEqualTo(java.time.Instant.parse("2027-02-01T10:00:00Z"));
        verify(pedidos, times(1)).findByEstagio_IdInAndEstado(anyCollection(), any());
    }

    @Test
    void semAcompanhamentoMostraHorasDeclaradasESemPrazoDaFicha() {
        Estagio e = externoEmCurso(9);
        e.setEstado(com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.CONCLUIDO);
        e.setSemAcompanhamento(true);
        e.setHorasDeclaradas(new BigDecimal("120.0"));
        comEstagios(e);
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.semAcompanhamento()).isTrue();
        assertThat(a.horasDeclaradas()).isEqualByComparingTo("120");
        assertThat(a.prazoFicha()).isNull();
    }

    @Test
    void relatorioDevolvidoVemMarcado() {
        Estagio e = externoEmCurso(10);
        e.setEstado(com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.CONCLUIDO);
        e.setSemAcompanhamento(true);
        comEstagios(e);
        var av = new com.insutec.gestao_estagios.avaliacao.entity.Avaliacao();
        av.setId(70L);
        av.setEstagio(e);
        av.setEstado(com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao.EM_CURSO);
        when(avaliacoes.findByEstagio_IdIn(any())).thenReturn(List.of(av));
        var r = new com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio();
        r.setAvaliacao(av);
        r.setDevolvidoEm(java.time.Instant.parse("2027-02-01T10:00:00Z"));
        when(relatorios.findByAvaliacao_IdInAndTipo(any(), any())).thenReturn(List.of(r));
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.relatorioEntregue()).isTrue();
        assertThat(a.relatorioDevolvido()).isTrue();
    }
}
