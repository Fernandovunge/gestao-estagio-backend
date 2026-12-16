package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.dto.ClassificacaoRequest;
import com.insutec.gestao_estagios.avaliacao.dto.FechoRequest;
import com.insutec.gestao_estagios.avaliacao.dto.MotivoReaberturaRequest;
import com.insutec.gestao_estagios.avaliacao.entity.*;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.ClassificacaoCriterioRepository;
import com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClassificacaoServiceTest {

    @Mock private AcessoEstagio acessoEstagio;
    @Mock private AvaliacaoRepository avaliacaoRepository;
    @Mock private ClassificacaoCriterioRepository classificacaoRepository;
    @Mock private FichaEmpresaRepository fichaRepository;
    @Mock private RelatorioEstagioRepository relatorioRepository;
    @Mock private RegistoDiarioRepository registoRepository;
    @Mock private HistoricoAvaliacoes historico;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private ConsultaAvaliacaoService consulta;

    private final Authentication ori = autenticacao(30, "ORIENTADOR");
    private final Authentication coord = autenticacao(50, "INSTITUICAO");
    private Estagio estagio;
    private Avaliacao avaliacao;
    private final List<ClassificacaoCriterio> criterios = new ArrayList<>();
    private FichaEmpresa ficha;
    private RelatorioEstagio relatorio;

    // Fim do estágio 2026-12-31: prazo da ficha 2027-01-07, do relatório 2027-01-15.
    private static final String DENTRO = "2027-01-05T10:00:00Z";
    private static final String DEPOIS = "2027-01-20T10:00:00Z";

    @BeforeEach
    void preparar() {
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 12, 31));
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        avaliacao = new Avaliacao();
        avaliacao.setId(9L);
        avaliacao.setEstagio(estagio);
        avaliacao.setEstado(EstadoAvaliacao.EM_CURSO);
        ficha = new FichaEmpresa();
        ficha.setResultado(new BigDecimal("4.0"));
        ficha.setSubmetidaEm(Instant.parse("2027-01-03T10:00:00Z"));
        relatorio = new RelatorioEstagio();
        lenient().when(acessoEstagio.doOrientador(1L, ori)).thenReturn(estagio);
        lenient().when(acessoEstagio.daCoordenacao(1L, coord)).thenReturn(estagio);
        lenient().when(avaliacaoRepository.findByEstagioIdParaAtualizar(1L)).thenReturn(Optional.of(avaliacao));
        lenient().when(avaliacaoRepository.save(any(Avaliacao.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(classificacaoRepository.findByAvaliacao_IdOrderByCriterio(9L)).thenAnswer(inv -> criterios.stream()
                .sorted(Comparator.comparing(ClassificacaoCriterio::getCriterio)).toList());
        lenient().when(classificacaoRepository.existsByAvaliacao_Id(9L)).thenAnswer(inv -> !criterios.isEmpty());
        lenient().when(classificacaoRepository.save(any(ClassificacaoCriterio.class))).thenAnswer(inv -> {
            ClassificacaoCriterio c = inv.getArgument(0);
            if (!criterios.contains(c)) {
                criterios.add(c);
            }
            return c;
        });
        lenient().when(fichaRepository.findByAvaliacao_Id(9L)).thenAnswer(inv -> Optional.ofNullable(ficha));
        lenient().when(relatorioRepository.findByAvaliacao_IdAndTipo(9L, TipoRelatorio.FINAL))
                .thenAnswer(inv -> Optional.ofNullable(relatorio));
        lenient().when(registoRepository.countByEstagio_IdAndEstadoIn(eq(1L), any())).thenReturn(0L);
        lenient().when(registoRepository.horasValidadas(1L)).thenReturn(new BigDecimal("320.0"));
        lenient().when(usuarioAtual.usuario(any())).thenReturn(usuario(30, "ori@x.ao", "ORIENTADOR"));
    }

    private ClassificacaoService em(String instante) {
        return new ClassificacaoService(new AcessoAvaliacao(acessoEstagio, avaliacaoRepository), avaliacaoRepository,
                classificacaoRepository, fichaRepository, relatorioRepository, registoRepository, historico,
                usuarioAtual, new AvaliacaoProperties(), consulta, relogio(instante));
    }

    private static Map<CriterioRelatorio, BigDecimal> todos(String nota, CriterioRelatorio... menos) {
        Map<CriterioRelatorio, BigDecimal> m = new EnumMap<>(CriterioRelatorio.class);
        for (CriterioRelatorio c : CriterioRelatorio.values()) {
            m.put(c, new BigDecimal(nota));
        }
        for (CriterioRelatorio c : menos) {
            m.remove(c);
        }
        return m;
    }

    private static final String PARECER = "Estágio bem conduzido, relatório claro e completo.";

    private void classificar(Map<CriterioRelatorio, BigDecimal> notas, String parecer) {
        em(DENTRO).guardar(1L, new ClassificacaoRequest(notas, Map.of(), parecer), ori);
    }

    private static void falha(Runnable r, String mensagem) {
        assertThatThrownBy(r::run).isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
    }

    private static final FechoRequest NADA = new FechoRequest(null, null);

    @Test
    void registosPorDecidir() {
        when(registoRepository.countByEstagio_IdAndEstadoIn(eq(1L), any())).thenReturn(2L);
        falha(() -> em(DENTRO).fechar(1L, NADA, ori), "Há 2 registos por decidir.");
    }

    @Test
    void fichaNaoSubmetidaAntesDoPrazo() {
        ficha = null;
        falha(() -> em(DENTRO).fechar(1L, new FechoRequest(true, null), ori), "A ficha da empresa ainda não foi submetida.");
    }

    @Test
    void fichaNaoSubmetidaDepoisDoPrazoSemOpcao() {
        ficha = null;
        falha(() -> em(DEPOIS).fechar(1L, NADA, ori), "A ficha da empresa ainda não foi submetida.");
    }

    @Test
    void semRelatorioAntesDoPrazo() {
        relatorio = null;
        falha(() -> em(DENTRO).fechar(1L, new FechoRequest(null, true), ori), "O relatório final ainda não foi entregue.");
    }

    @Test
    void criteriosEmFalta() {
        classificar(todos("14", CriterioRelatorio.B, CriterioRelatorio.D), PARECER);
        falha(() -> em(DENTRO).fechar(1L, NADA, ori), "Faltam critérios por classificar: B, D.");
    }

    @Test
    void parecerObrigatorio() {
        classificar(todos("14"), "Curto.");
        falha(() -> em(DENTRO).fechar(1L, NADA, ori), "O parecer é obrigatório.");
    }

    @Test
    void fechaComNotaEResultado() {
        classificar(todos("14"), PARECER);
        em(DENTRO).fechar(1L, NADA, ori);

        assertThat(avaliacao.getEstado()).isEqualTo(EstadoAvaliacao.FECHADA);
        assertThat(avaliacao.getNotaFinal()).isEqualByComparingTo("14.3"); // h = 4,0 × 4 = 16
        assertThat(avaliacao.getResultado()).isEqualTo(ResultadoAvaliacao.APROVADO);
        assertThat(avaliacao.getHorasValidadas()).isEqualByComparingTo("320.0");
        assertThat(avaliacao.getFechadaEm()).isNotNull();
        verify(historico).registar(eq(avaliacao), eq("FECHADA"), any(), anyString());
    }

    @Test
    void fechaSemFichaDepoisDoPrazo() {
        ficha = null;
        classificar(todos("14"), PARECER);
        em(DEPOIS).fechar(1L, new FechoRequest(true, null), ori);

        assertThat(avaliacao.isSemFicha()).isTrue();
        assertThat(avaliacao.getNotaFinal()).isEqualByComparingTo("14.0");
    }

    @Test
    void semRelatorioReprova() {
        relatorio = null;
        em(DEPOIS).fechar(1L, new FechoRequest(null, true), ori);

        assertThat(avaliacao.getEstado()).isEqualTo(EstadoAvaliacao.FECHADA);
        assertThat(avaliacao.getResultado()).isEqualTo(ResultadoAvaliacao.REPROVADO);
        assertThat(avaliacao.getMotivoResultado()).isEqualTo("Relatório não entregue.");
        assertThat(avaliacao.getNotaFinal()).isNull();
    }

    @Test
    void horasInsuficientesReprovaComNota() {
        when(registoRepository.horasValidadas(1L)).thenReturn(new BigDecimal("72.5"));
        classificar(todos("16"), PARECER);
        em(DENTRO).fechar(1L, NADA, ori);

        assertThat(avaliacao.getNotaFinal()).isEqualByComparingTo("16.0");
        assertThat(avaliacao.getResultado()).isEqualTo(ResultadoAvaliacao.REPROVADO);
        assertThat(avaliacao.getMotivoResultado()).isEqualTo("Horas insuficientes (72,5 de 80).");
    }

    @Test
    void notaForaDosLimites422() {
        falha(() -> classificar(Map.of(CriterioRelatorio.A, new BigDecimal("20.5")), null),
                "Cada critério tem de ser de 0 a 20, em meios valores.");
        falha(() -> classificar(Map.of(CriterioRelatorio.A, new BigDecimal("14.3")), null),
                "Cada critério tem de ser de 0 a 20, em meios valores.");
    }

    @Test
    void fechadaNaoSeClassifica422() {
        avaliacao.setEstado(EstadoAvaliacao.FECHADA);
        falha(() -> classificar(todos("14"), PARECER), "A avaliação está fechada.");
    }

    @Test
    void reabrirSoFechada() {
        falha(() -> em(DENTRO).reabrir(1L, new MotivoReaberturaRequest("Erro na nota do critério A."), coord),
                "Só é possível reabrir uma avaliação fechada.");
    }

    @Test
    void reabertaFechaDeNovoRecalculaEHistorico() {
        classificar(todos("14"), PARECER);
        em(DENTRO).fechar(1L, NADA, ori);
        em(DENTRO).reabrir(1L, new MotivoReaberturaRequest("Erro na nota do critério A."), coord);
        assertThat(avaliacao.getEstado()).isEqualTo(EstadoAvaliacao.REABERTA);

        Map<CriterioRelatorio, BigDecimal> novo = todos("14");
        novo.put(CriterioRelatorio.A, new BigDecimal("18"));
        classificar(novo, PARECER);
        em(DENTRO).fechar(1L, NADA, ori);

        assertThat(avaliacao.getNotaFinal()).isEqualByComparingTo("14.8"); // (18 + 6×14 + 16) / 8 = 14,75
        InOrder ordem = inOrder(historico);
        ordem.verify(historico).registar(eq(avaliacao), eq("FECHADA"), any(), anyString());
        ordem.verify(historico).registar(eq(avaliacao), eq("REABERTA"), any(), eq("Erro na nota do critério A."));
        ordem.verify(historico).registar(eq(avaliacao), eq("FECHADA"), any(), anyString());
    }

    @Test
    void naoClassificaSemRelatorio() {
        relatorio = null;
        falha(() -> classificar(todos("14"), PARECER), "O relatório final ainda não foi entregue.");
        assertThat(criterios).isEmpty();
    }

    @Test
    void parecerSemNotasNaoExigeRelatorio() {
        relatorio = null;
        em(DENTRO).guardar(1L, new ClassificacaoRequest(Map.of(), Map.of(), PARECER), ori);
        assertThat(avaliacao.getParecer()).isEqualTo(PARECER);
    }

    // ---- estágio sem acompanhamento (externo já concluído, spec 2026-11-21) ----

    @Test
    void fechoUsaHorasDeclaradas() {
        estagio.setExterno(true);
        estagio.setSemAcompanhamento(true);
        estagio.setHorasDeclaradas(new BigDecimal("120.0"));
        classificar(todos("14"), PARECER);
        em(DEPOIS).fechar(1L, NADA, ori);
        assertThat(avaliacao.getResultado()).isEqualTo(ResultadoAvaliacao.APROVADO);
        assertThat(avaliacao.getNotaFinal()).isEqualByComparingTo("14.0"); // externo: sem h)
        assertThat(avaliacao.getMotivoResultado()).isNull();
        assertThat(avaliacao.getHorasValidadas()).isEqualByComparingTo("120.0");
    }

    @Test
    void externoFechaSemFichaLogoNoPrazo() {
        estagio.setExterno(true);
        ficha = null;
        classificar(todos("14"), PARECER);
        em(DENTRO).fechar(1L, NADA, ori);
        assertThat(avaliacao.isSemFicha()).isTrue();
        assertThat(avaliacao.getNotaFinal()).isEqualByComparingTo("14.0");
    }

    @Test
    void externoIgnoraUmaFichaAntiga() {
        // Uma ficha submetida antes de 2026-12-16 deixa de contar: a nota sai só de a)–g).
        estagio.setExterno(true);
        classificar(todos("14"), PARECER);
        em(DENTRO).fechar(1L, NADA, ori);
        assertThat(avaliacao.isSemFicha()).isTrue();
        assertThat(avaliacao.getNotaFinal()).isEqualByComparingTo("14.0");
    }

    @Test
    void relatorioDevolvidoBloqueiaClassificacaoEFecho() {
        estagio.setSemAcompanhamento(true);
        relatorio.setDevolvidoEm(Instant.parse("2027-01-04T10:00:00Z"));
        falha(() -> classificar(todos("14"), PARECER), "O relatório foi devolvido; aguarde a nova versão.");
        falha(() -> em(DENTRO).fechar(1L, NADA, ori), "O relatório foi devolvido; aguarde a nova versão.");
    }
}
