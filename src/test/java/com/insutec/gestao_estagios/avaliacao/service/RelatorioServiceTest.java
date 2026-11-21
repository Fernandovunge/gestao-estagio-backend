package com.insutec.gestao_estagios.avaliacao.service;

import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.avaliacao.eventos.AvaliacaoRegistada;
import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.dto.ComentarioRequest;
import com.insutec.gestao_estagios.avaliacao.dto.RelatorioResponse;
import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.ClassificacaoCriterioRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RelatorioServiceTest {

    @Mock private ApplicationEventPublisher eventos;
    @Mock private AcessoEstagio acessoEstagio;
    @Mock private AvaliacaoRepository avaliacaoRepository;
    @Mock private RelatorioEstagioRepository relatorioRepository;
    @Mock private ClassificacaoCriterioRepository classificacaoRepository;
    @Mock private ArmazenamentoFicheiros armazenamento;
    @Mock private HistoricoAvaliacoes historico;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository fichaRepository;
    @Mock private com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository pedidosExternos;

    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final Authentication sup = autenticacao(20, "SUPERVISOR");
    private final AvaliacaoProperties props = new AvaliacaoProperties();
    private Estagio estagio;
    private Avaliacao avaliacao;
    private RelatorioEstagio guardado;

    private static final MockMultipartFile PDF =
            new MockMultipartFile("ficheiro", "relatorio.pdf", "application/pdf", com.insutec.gestao_estagios.apoio.PdfDeTeste.VALIDO);

    @BeforeEach
    void preparar() {
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 12, 31));
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        avaliacao = new Avaliacao();
        avaliacao.setId(9L);
        avaliacao.setEstagio(estagio);
        avaliacao.setEstado(EstadoAvaliacao.EM_CURSO);
        lenient().when(acessoEstagio.doEstudante(1L, aluno)).thenReturn(estagio);
        lenient().when(acessoEstagio.paraLeitura(1L, sup)).thenReturn(estagio);
        lenient().when(acessoEstagio.paraLeitura(1L, aluno)).thenReturn(estagio);
        lenient().when(acessoEstagio.ehEstudante(estagio, aluno)).thenReturn(true);
        lenient().when(avaliacaoRepository.findByEstagio_Id(1L)).thenReturn(Optional.of(avaliacao));
        lenient().when(avaliacaoRepository.findByEstagioIdParaAtualizar(1L)).thenReturn(Optional.of(avaliacao));
        lenient().when(relatorioRepository.findByAvaliacao_IdAndTipo(any(), any())).thenAnswer(inv -> Optional.ofNullable(guardado));
        lenient().when(relatorioRepository.save(any(RelatorioEstagio.class))).thenAnswer(inv -> guardado = inv.getArgument(0));
        lenient().when(armazenamento.guardarPdf(any(), anyString(), any(), org.mockito.ArgumentMatchers.anyLong())).thenAnswer(inv -> {
            Ficheiro f = new Ficheiro();
            f.setNomeOriginal("relatorio.pdf");
            f.setTamanhoBytes(17L);
            return f;
        });
        lenient().when(usuarioAtual.usuario(any())).thenReturn(usuario(10, "a@x.ao", "ESTUDANTE"));
    }

    private RelatorioService em(String instante) {
        return new RelatorioService(new AcessoAvaliacao(acessoEstagio, avaliacaoRepository), acessoEstagio,
                relatorioRepository, classificacaoRepository, fichaRepository, armazenamento, historico, usuarioAtual, props,
                pedidosExternos, relogio(instante), eventos);
    }

    private static void falha(Runnable r, String mensagem) {
        assertThatThrownBy(r::run).isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
    }

    @Test
    void entregaNoPrazo() {
        RelatorioResponse r = em("2027-01-10T10:00:00Z").entregarFinal(1L, PDF, aluno);
        assertThat(r.tipo()).isEqualTo(TipoRelatorio.FINAL);
        assertThat(r.noPrazo()).isTrue();
        assertThat(r.prazo()).isEqualTo(LocalDate.of(2027, 1, 15));
    }

    @Test
    void entregaTardiaMarcadaForaDoPrazo() {
        assertThat(em("2027-01-16T10:00:00Z").entregarFinal(1L, PDF, aluno).noPrazo()).isFalse();
    }

    @Test
    void substituiAntesDaClassificacao() {
        em("2027-01-10T10:00:00Z").entregarFinal(1L, PDF, aluno);
        Ficheiro primeiro = guardado.getFicheiro();

        em("2027-01-11T10:00:00Z").entregarFinal(1L, PDF, aluno);

        verify(armazenamento).apagar(primeiro);
        assertThat(guardado.getFicheiro()).isNotSameAs(primeiro);
    }

    @Test
    void naoSubstituiDepoisDaClassificacao422() {
        em("2027-01-10T10:00:00Z").entregarFinal(1L, PDF, aluno);
        when(classificacaoRepository.existsByAvaliacao_Id(9L)).thenReturn(true);
        falha(() -> em("2027-01-11T10:00:00Z").entregarFinal(1L, PDF, aluno), "O relatório já está a ser classificado.");
    }

    @Test
    void antesDoFimDoEstagio422() {
        estagio.setEstado(EstadoEstagio.EM_CURSO);
        falha(() -> em("2026-12-10T10:00:00Z").entregarFinal(1L, PDF, aluno),
                "A avaliação só começa quando o estágio terminar.");
    }

    @Test
    void intercalarDesligado404() {
        assertThatThrownBy(() -> em("2026-12-10T10:00:00Z").entregarIntercalar(1L, PDF, aluno))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("O relatório intercalar não está ativo.");
    }

    @Test
    void intercalarLigadoDuranteOEstagio() {
        props.setRelatorioIntercalar(true);
        estagio.setEstado(EstadoEstagio.EM_CURSO);
        RelatorioResponse r = em("2026-12-01T10:00:00Z").entregarIntercalar(1L, PDF, aluno);
        assertThat(r.tipo()).isEqualTo(TipoRelatorio.INTERCALAR);
        assertThat(r.noPrazo()).isTrue();
    }

    @Test
    void orientadorComentaIntercalar() {
        props.setRelatorioIntercalar(true);
        estagio.setEstado(EstadoEstagio.EM_CURSO);
        em("2026-12-01T10:00:00Z").entregarIntercalar(1L, PDF, aluno);
        Authentication ori = autenticacao(30, "ORIENTADOR");
        when(acessoEstagio.doOrientador(1L, ori)).thenReturn(estagio);

        RelatorioResponse r = em("2026-12-05T10:00:00Z").comentarIntercalar(1L, new ComentarioRequest("Bom progresso."), ori);

        assertThat(r.comentarioOrientador()).isEqualTo("Bom progresso.");
        org.mockito.Mockito.verify(eventos).publishEvent(org.mockito.ArgumentMatchers.<Object>argThat(e -> e instanceof AvaliacaoRegistada a && "INTERCALAR_COMENTADO".equals(a.evento())));
    }

    @Test
    void supervisorNaoDescarrega404() {
        em("2027-01-10T10:00:00Z").entregarFinal(1L, PDF, aluno);
        assertThatThrownBy(() -> em("2027-01-10T10:00:00Z").descarregar(1L, TipoRelatorio.FINAL, sup))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Relatório não encontrado.");
    }

    @Test
    void pdfInvalido422() {
        MockMultipartFile png = new MockMultipartFile("ficheiro", "x.png", "image/png", new byte[]{1, 2, 3});
        falha(() -> em("2027-01-10T10:00:00Z").entregarFinal(1L, png, aluno), "Só são aceites ficheiros PDF.");
    }

    // ---- estágio sem acompanhamento (externo já concluído, spec 2026-11-21) ----

    @Test
    void estudanteNaoSubstituiRelatorioSemDevolucao() {
        estagio.setSemAcompanhamento(true);
        guardado = new RelatorioEstagio();
        guardado.setTipo(TipoRelatorio.FINAL);
        guardado.setFicheiro(new Ficheiro());
        falha(() -> em("2027-01-10T10:00:00Z").entregarFinal(1L, PDF, aluno),
                "O relatório só se substitui quando o orientador o devolver.");
    }

    @Test
    void prazoNuloSemAcompanhamento() {
        estagio.setSemAcompanhamento(true);
        assertThat(em("2027-01-10T10:00:00Z").prazo(avaliacao, TipoRelatorio.FINAL)).isNull();
    }

    private final Authentication ori = autenticacao(30, "ORIENTADOR");
    private final com.insutec.gestao_estagios.avaliacao.dto.DevolucaoRequest motivo =
            new com.insutec.gestao_estagios.avaliacao.dto.DevolucaoRequest(" Falta a ficha da empresa. ");

    /** Estágio sem acompanhamento com o relatório do pedido (ficheiro 8) já entregue. */
    private Ficheiro doPedido() {
        estagio.setExterno(true);
        estagio.setSemAcompanhamento(true);
        lenient().when(acessoEstagio.doOrientador(1L, ori)).thenReturn(estagio);
        Ficheiro f = new Ficheiro();
        f.setId(8L);
        f.setNomeOriginal("relatorio.pdf");
        f.setTamanhoBytes(9L);
        guardado = new RelatorioEstagio();
        guardado.setAvaliacao(avaliacao);
        guardado.setTipo(TipoRelatorio.FINAL);
        guardado.setFicheiro(f);
        guardado.setNoPrazo(true);
        lenient().when(pedidosExternos.existsByRelatorio_Id(8L)).thenReturn(true);
        return f;
    }

    @Test
    void devolverGuardaMotivo() {
        doPedido();
        RelatorioResponse r = em("2027-01-10T10:00:00Z").devolver(1L, motivo, ori);
        assertThat(guardado.getDevolvidoEm()).isNotNull();
        assertThat(guardado.getMotivoDevolucao()).isEqualTo("Falta a ficha da empresa.");
        assertThat(r.motivoDevolucao()).isEqualTo("Falta a ficha da empresa.");
        verify(historico).registar(org.mockito.ArgumentMatchers.eq(avaliacao), org.mockito.ArgumentMatchers.eq("RELATORIO_DEVOLVIDO"),
                any(), org.mockito.ArgumentMatchers.eq("Falta a ficha da empresa."));
    }

    @Test
    void devolverDepoisDaFichaSubmetidaDa422() {
        doPedido();
        when(fichaRepository.findByAvaliacao_Id(9L)).thenReturn(Optional.of(fichaSubmetida()));
        falha(() -> em("2027-01-10T10:00:00Z").devolver(1L, motivo, ori), "Já não é possível devolver o relatório.");
    }

    @Test
    void devolverDuasVezesSemReenvioDa422() {
        doPedido();
        em("2027-01-10T10:00:00Z").devolver(1L, motivo, ori);
        falha(() -> em("2027-01-10T10:00:00Z").devolver(1L, motivo, ori), "Já não é possível devolver o relatório.");
    }

    @Test
    void devolverComAvaliacaoFechadaDa422() {
        doPedido();
        avaliacao.setEstado(EstadoAvaliacao.FECHADA);
        falha(() -> em("2027-01-10T10:00:00Z").devolver(1L, motivo, ori), "Já não é possível devolver o relatório.");
    }

    @Test
    void devolverEstagioNormalDa404() {
        lenient().when(acessoEstagio.doOrientador(1L, ori)).thenReturn(estagio);
        guardado = new RelatorioEstagio();
        guardado.setTipo(TipoRelatorio.FINAL);
        assertThatThrownBy(() -> em("2027-01-10T10:00:00Z").devolver(1L, motivo, ori))
                .isInstanceOf(com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException.class)
                .hasMessage("Relatório não encontrado.");
    }

    @Test
    void reenvioLimpaDevolucaoENaoApagaORelatorioDoPedido() {
        Ficheiro original = doPedido();
        em("2027-01-10T10:00:00Z").devolver(1L, motivo, ori);

        RelatorioResponse r = em("2027-01-12T10:00:00Z").entregarFinal(1L, PDF, aluno);

        assertThat(guardado.getDevolvidoEm()).isNull();
        assertThat(guardado.getMotivoDevolucao()).isNull();
        assertThat(guardado.getFicheiro()).isNotSameAs(original);
        assertThat(r.noPrazo()).isTrue();
        verify(armazenamento, org.mockito.Mockito.never()).apagar(any());
        verify(historico).registar(org.mockito.ArgumentMatchers.eq(avaliacao), org.mockito.ArgumentMatchers.eq("RELATORIO_REENVIADO"),
                any(), anyString());
    }

    private com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa fichaSubmetida() {
        var f = new com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa();
        f.setSubmetidaEm(java.time.Instant.parse("2027-01-09T10:00:00Z"));
        return f;
    }

    @Test
    void reenvioApagaVersoesIntermediasMasNuncaODoPedido() {
        Ficheiro original = doPedido();
        em("2027-01-10T10:00:00Z").devolver(1L, motivo, ori);
        em("2027-01-12T10:00:00Z").entregarFinal(1L, PDF, aluno);
        Ficheiro segunda = guardado.getFicheiro();
        segunda.setId(20L);
        em("2027-01-13T10:00:00Z").devolver(1L, motivo, ori);
        em("2027-01-14T10:00:00Z").entregarFinal(1L, PDF, aluno);
        verify(armazenamento, org.mockito.Mockito.never()).apagar(original);
        verify(armazenamento).apagar(segunda);
    }

    @Test
    void intercalarSemAcompanhamentoDa404() {
        props.setRelatorioIntercalar(true);
        doPedido();
        assertThatThrownBy(() -> em("2027-01-10T10:00:00Z").entregarIntercalar(1L, PDF, aluno))
                .isInstanceOf(com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException.class);
    }
}
