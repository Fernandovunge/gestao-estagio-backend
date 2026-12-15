package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.dto.DadosEmpresaRequest;
import com.insutec.gestao_estagios.avaliacao.dto.FichaRequest;
import com.insutec.gestao_estagios.avaliacao.dto.FichaResponse;
import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.CriterioFicha;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository;
import com.insutec.gestao_estagios.empresas.entity.TipoEmpresa;
import com.insutec.gestao_estagios.estagios.dto.ResumoResponse;
import com.insutec.gestao_estagios.estagios.entity.Aviso;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;
import com.insutec.gestao_estagios.estagios.service.ResumoService;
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
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import com.insutec.gestao_estagios.apoio.PdfDeTeste;
import com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FichaServiceTest {

    @Mock private AcessoEstagio acessoEstagio;
    @Mock private AvaliacaoRepository avaliacaoRepository;
    @Mock private FichaEmpresaRepository fichaRepository;
    @Mock private HistoricoAvaliacoes historico;
    @Mock private ResumoService resumoService;
    @Mock private RegistoDiarioRepository registoRepository;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private ArmazenamentoFicheiros armazenamento;
    @Mock private RelatorioEstagioRepository relatorioRepository;

    private final Authentication sup = autenticacao(20, "SUPERVISOR");
    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private Estagio estagio;
    private Avaliacao avaliacao;
    private FichaEmpresa guardada;

    @BeforeEach
    void preparar() {
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 12, 31));
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        avaliacao = new Avaliacao();
        avaliacao.setId(9L);
        avaliacao.setEstagio(estagio);
        avaliacao.setEstado(EstadoAvaliacao.EM_CURSO);
        lenient().when(acessoEstagio.doAcompanhante(1L, sup)).thenReturn(estagio);
        lenient().when(acessoEstagio.paraLeitura(1L, sup)).thenReturn(estagio);
        lenient().when(acessoEstagio.paraLeitura(1L, aluno)).thenReturn(estagio);
        lenient().when(acessoEstagio.ehAcompanhante(estagio, sup)).thenReturn(true);
        lenient().when(avaliacaoRepository.findByEstagio_Id(1L)).thenReturn(Optional.of(avaliacao));
        lenient().when(avaliacaoRepository.findByEstagioIdParaAtualizar(1L)).thenReturn(Optional.of(avaliacao));
        lenient().when(fichaRepository.findByAvaliacao_Id(9L)).thenAnswer(inv -> Optional.ofNullable(guardada));
        lenient().when(fichaRepository.save(any(FichaEmpresa.class))).thenAnswer(inv -> guardada = inv.getArgument(0));
        lenient().when(resumoService.calcular(estagio)).thenReturn(resumo(96.0, 80.0));
        lenient().when(registoRepository.horasValidadas(1L)).thenReturn(new BigDecimal("320.0"));
        lenient().when(usuarioAtual.usuario(any())).thenReturn(usuario(20, "sup@x.ao", "SUPERVISOR"));
    }

    private FichaService em(String instante) {
        AcessoAvaliacao acesso = new AcessoAvaliacao(acessoEstagio, avaliacaoRepository);
        return new FichaService(acesso, acessoEstagio, fichaRepository, historico, resumoService, registoRepository,
                usuarioAtual, new AvaliacaoProperties(), armazenamento, relatorioRepository, relogio(instante));
    }

    private static ResumoResponse resumo(Double assiduidade, Double pontualidadeChegada) {
        Map<Aviso, Integer> avisos = new EnumMap<>(Aviso.class);
        for (Aviso a : Aviso.values()) {
            avisos.put(a, a == Aviso.ATRASO ? 3 : 0);
        }
        return new ResumoResponse(40, 38, 1, 2, assiduidade, 100.0, pontualidadeChegada,
                new BigDecimal("320.0"), new BigDecimal("330.0"), new BigDecimal("320.0"), BigDecimal.ZERO,
                new ResumoResponse.Registos(0, 38, 0, 0, 2, 0), new ResumoResponse.Atividades(8, 5, 1, 1, 1, 0, 71.4, 0, 0, new ResumoResponse.Progresso(0, 0)), 0, avisos);
    }

    private static Map<CriterioFicha, Integer> notas(int... v) {
        Map<CriterioFicha, Integer> m = new EnumMap<>(CriterioFicha.class);
        CriterioFicha[] cs = CriterioFicha.values();
        for (int i = 0; i < v.length; i++) {
            m.put(cs[i], v[i]);
        }
        return m;
    }

    private static final DadosEmpresaRequest DADOS = new DadosEmpresaRequest(TipoEmpresa.PRIVADA, "Tecnologia", "Luanda");

    private static void falha(Runnable r, String mensagem) {
        assertThatThrownBy(r::run).isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
    }

    @Test
    void sugestoesDaPresenca() {
        FichaResponse f = em("2027-01-03T10:00:00Z").obter(1L, sup);
        assertThat(f.sugestaoAssiduidade()).isEqualTo(5);
        assertThat(f.sugestaoPontualidade()).isEqualTo(3);
        assertThat(f.prova().atrasos()).isEqualTo(3);
        assertThat(f.atividades()).isEqualTo(new ResumoResponse.Atividades(8, 5, 1, 1, 1, 0, 71.4, 0, 0, new ResumoResponse.Progresso(0, 0)));
        assertThat(f.horasTotal()).isEqualByComparingTo("320.0");
        assertThat(f.prazo()).isEqualTo(LocalDate.of(2027, 1, 7));
    }

    @Test
    void semDadosSemSugestao() {
        when(resumoService.calcular(estagio)).thenReturn(resumo(null, null));
        FichaResponse f = em("2027-01-03T10:00:00Z").obter(1L, sup);
        assertThat(f.sugestaoAssiduidade()).isNull();
        assertThat(f.sugestaoPontualidade()).isNull();
    }

    @Test
    void valorForaDe1a5() {
        falha(() -> em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(6), null, null), sup),
                "Cada critério tem de estar entre 1 e 5.");
    }

    @Test
    void submeterSemTodosOsCriterios() {
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3), null, DADOS), sup);
        falha(() -> em("2027-01-03T10:00:00Z").submeter(1L, sup), "Faltam critérios na ficha: RESPONSABILIDADE.");
    }

    @Test
    void submeterSemDadosDaEmpresa() {
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3, 4), null, null), sup);
        falha(() -> em("2027-01-03T10:00:00Z").submeter(1L, sup), "Faltam dados da empresa: tipo, setor ou localidade.");
    }

    @Test
    void submeterCalculaResultado() {
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3, 4), "Bom estagiário.", DADOS), sup);
        FichaResponse f = em("2027-01-03T10:00:00Z").submeter(1L, sup);
        assertThat(f.resultado()).isEqualByComparingTo("4.1"); // 33 / 8 = 4,125
        assertThat(f.submetidaEm()).isNotNull();
        assertThat(f.foraDoPrazo()).isFalse();
        verify(historico).registar(eq(avaliacao), eq("FICHA_SUBMETIDA"), any(), any());
    }

    @Test
    void dadosEmpresaSoPreenchemVazios() {
        estagio.getEmpresa().setSetorAtividade("Banca");
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4), null, DADOS), sup);
        assertThat(estagio.getEmpresa().getSetorAtividade()).isEqualTo("Banca");
        assertThat(estagio.getEmpresa().getLocalidade()).isEqualTo("Luanda");
        assertThat(estagio.getEmpresa().getTipo()).isEqualTo(TipoEmpresa.PRIVADA);
    }

    @Test
    void foraDoPrazoMarcado() {
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3, 4), null, DADOS), sup);
        FichaResponse f = em("2027-01-08T10:00:00Z").submeter(1L, sup); // prazo 2027-01-07
        assertThat(f.foraDoPrazo()).isTrue();
    }

    @Test
    void estudanteSoVeDepoisDeSubmetida() {
        assertThatThrownBy(() -> em("2027-01-03T10:00:00Z").obter(1L, aluno))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("A ficha ainda não foi submetida.");
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3, 4), null, DADOS), sup);
        em("2027-01-03T10:00:00Z").submeter(1L, sup);
        assertThat(em("2027-01-03T10:00:00Z").obter(1L, aluno).resultado()).isEqualByComparingTo("4.1");
    }

    @Test
    void alterarDepoisDeSubmetidaFicaNoHistorico() {
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3, 4), null, DADOS), sup);
        em("2027-01-03T10:00:00Z").submeter(1L, sup);
        em("2027-01-04T10:00:00Z").guardar(1L, new FichaRequest(notas(5), null, null), sup);
        verify(historico).registar(eq(avaliacao), eq("FICHA_ALTERADA"), any(), any());
        assertThat(guardada.getResultado()).isEqualByComparingTo("4.3"); // 34 / 8 = 4,25 → 4,3
    }

    @Test
    void antesDoFimDoEstagio422() {
        estagio.setEstado(EstadoEstagio.EM_CURSO);
        falha(() -> em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4), null, null), sup),
                "A avaliação só começa quando o estágio terminar.");
    }

    // ---- estágio externo: ficha assinada em PDF ----

    private final org.springframework.security.core.Authentication aluno10 = autenticacao(10, "ESTUDANTE");
    private final org.springframework.mock.web.MockMultipartFile assinada = new org.springframework.mock.web.MockMultipartFile(
            "ficheiro", "ficha.pdf", "application/pdf", PdfDeTeste.VALIDO);

    private Ficheiro ficheiroPdf(long id) {
        var f = new Ficheiro();
        f.setId(id);
        f.setNomeOriginal("ficha.pdf");
        f.setTamanhoBytes(8L);
        return f;
    }

    @Test
    void estudanteDoExternoEnviaFichaAssinada() {
        estagio.setExterno(true);
        when(acessoEstagio.doEstudante(1L, aluno10)).thenReturn(estagio);
        when(armazenamento.guardarPdf(any(), eq("fichas"), any())).thenReturn(ficheiroPdf(70));

        FichaResponse f = em("2027-01-03T10:00:00Z").enviarFicheiro(1L, assinada, aluno10);

        assertThat(guardada.getFicheiro().getId()).isEqualTo(70L);
        assertThat(f.ficheiro().id()).isEqualTo(70L);
        assertThat(f.externo()).isTrue();
    }

    @Test
    void reenviarSubstituiOAnterior() {
        estagio.setExterno(true);
        when(acessoEstagio.doEstudante(1L, aluno10)).thenReturn(estagio);
        when(armazenamento.guardarPdf(any(), eq("fichas"), any())).thenReturn(ficheiroPdf(70), ficheiroPdf(71));
        em("2027-01-03T10:00:00Z").enviarFicheiro(1L, assinada, aluno10);
        var primeiro = guardada.getFicheiro();

        em("2027-01-03T10:00:00Z").enviarFicheiro(1L, assinada, aluno10);

        assertThat(guardada.getFicheiro().getId()).isEqualTo(71L);
        verify(armazenamento).apagar(primeiro);
    }

    @Test
    void estudanteDeEstagioNormalNaoEnviaDa404() {
        when(acessoEstagio.doEstudante(1L, aluno10)).thenReturn(estagio);
        assertThatThrownBy(() -> em("2027-01-03T10:00:00Z").enviarFicheiro(1L, assinada, aluno10))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void submeterFichaNoExternoExigeOPdf() {
        estagio.setExterno(true);
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3, 4), null, DADOS), sup);
        falha(() -> em("2027-01-03T10:00:00Z").submeter(1L, sup), "Envie primeiro a ficha assinada pela empresa.");
    }

    @Test
    void trocarOPdfDepoisDeSubmetidaDa422() {
        estagio.setExterno(true);
        when(acessoEstagio.doEstudante(1L, aluno10)).thenReturn(estagio);
        when(armazenamento.guardarPdf(any(), eq("fichas"), any())).thenReturn(ficheiroPdf(70));
        em("2027-01-03T10:00:00Z").enviarFicheiro(1L, assinada, aluno10);
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3, 4), null, DADOS), sup);
        em("2027-01-03T10:00:00Z").submeter(1L, sup);

        falha(() -> em("2027-01-03T10:00:00Z").enviarFicheiro(1L, assinada, aluno10),
                "A ficha já foi submetida; já não se troca o PDF.");
    }

    // ---- estágio interno (spec 2026-11-23, secção 5) ----

    @Test
    void orientadorDoInternoSubmeteSemPdfComOSetorDoEstagioEOProfessor() {
        estagio.setInterno(true);
        estagio.setSetor("Departamento de Informática");
        estagio.setSupervisor(null);
        estagio.getOrientador().getUsuario().setNomeCompleto("Prof. Domingos");
        var empresa = estagio.getEmpresa();
        empresa.setTipo(TipoEmpresa.PRIVADA);
        empresa.setSetorAtividade("Ensino");
        empresa.setLocalidade("Luanda");
        // Os dados da empresa da instituição não mudam a partir da ficha de um estágio.
        em("2027-01-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3, 4), null,
                new DadosEmpresaRequest(TipoEmpresa.PUBLICA, "Outro", "Benguela")), sup);
        FichaResponse f = em("2027-01-03T10:00:00Z").submeter(1L, sup);

        assertThat(empresa.getTipo()).isEqualTo(TipoEmpresa.PRIVADA);
        assertThat(empresa.getLocalidade()).isEqualTo("Luanda");
        assertThat(f.submetidaEm()).isNotNull();
        assertThat(f.setorAtividade()).isEqualTo("Departamento de Informática");
        assertThat(f.supervisor().nome()).isEqualTo("Prof. Domingos");
        assertThat(f.externo()).isFalse();
        assertThat(f.interno()).isTrue();
    }

    // ---- estágio sem acompanhamento (externo já concluído, spec 2026-11-21) ----

    private void semAcompanhamento() {
        estagio.setExterno(true);
        estagio.setSemAcompanhamento(true);
        estagio.setHorasDeclaradas(new BigDecimal("120.0"));
    }

    @Test
    void submeterFichaSemAcompanhamentoNaoPedePdfEUsaHorasDeclaradas() {
        semAcompanhamento();
        em("2027-03-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4, 4, 4, 5, 5, 4, 3, 4), null, DADOS), sup);
        FichaResponse f = em("2027-03-03T10:00:00Z").submeter(1L, sup);
        assertThat(guardada.getHorasTotal()).isEqualByComparingTo("120.0");
        assertThat(guardada.isForaDoPrazo()).isFalse();
        assertThat(f.horasTotal()).isEqualByComparingTo("120.0");
        assertThat(f.prazo()).isNull();
    }

    @Test
    void enviarFicheiroSemAcompanhamentoDa404() {
        semAcompanhamento();
        when(acessoEstagio.doEstudante(1L, aluno10)).thenReturn(estagio);
        assertThatThrownBy(() -> em("2027-01-03T10:00:00Z").enviarFicheiro(1L, assinada, aluno10))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Ficha não encontrada.");
    }

    @Test
    void relatorioDevolvidoBloqueiaAFicha() {
        semAcompanhamento();
        var devolvido = new RelatorioEstagio();
        devolvido.setDevolvidoEm(java.time.Instant.parse("2027-01-04T10:00:00Z"));
        when(relatorioRepository.findByAvaliacao_IdAndTipo(9L, TipoRelatorio.FINAL))
                .thenReturn(Optional.of(devolvido));
        falha(() -> em("2027-03-03T10:00:00Z").guardar(1L, new FichaRequest(notas(4), null, DADOS), sup),
                "O relatório foi devolvido; aguarde a nova versão.");
        falha(() -> em("2027-03-03T10:00:00Z").submeter(1L, sup), "O relatório foi devolvido; aguarde a nova versão.");
    }
}
