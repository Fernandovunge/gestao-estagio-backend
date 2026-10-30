package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.ResultadoCarregamentoResponse;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.DocumentoOcorrencia;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemValidacao;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.entity.TipoOcorrencia;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.documentos.repository.DocumentoOcorrenciaRepository;
import com.insutec.gestao_estagios.documentos.repository.TipoDocumentoRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.documentos.service.TipoDocumentoServiceTest.tipo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CarregamentoDocumentoServiceTest {

    @Mock private DocumentoEstudanteRepository documentoRepository;
    @Mock private TipoDocumentoRepository tipoRepository;
    @Mock private EstudanteRepository estudanteRepository;
    @Mock private DocumentoOcorrenciaRepository ocorrenciaRepository;
    @Mock private ContaService contaService;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ArmazenamentoFicheiros armazenamento;

    private CarregamentoDocumentoService servico;
    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Instituicao outra = instituicao(2, "OUTRA");
    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");
    private final Usuario coordenador = usuario(3, "coord@x.ao", "INSTITUICAO");
    private TipoDocumento notas;
    private Estudante ana;
    private Estudante bruno;

    @BeforeEach
    void preparar() {
        servico = new CarregamentoDocumentoService(documentoRepository, tipoRepository, estudanteRepository,
                ocorrenciaRepository, contaService, new UsuarioAtual(usuarioRepository), armazenamento,
                new TransactionTemplate(mock(PlatformTransactionManager.class)));
        notas = tipo(7, "Declaração com notas", true, true, insutec);
        notas.setOrigem(OrigemDocumento.INSTITUICAO);
        notas.setExigeValidacao(false);
        ana = estudante(10, "INF2026A01", insutec);
        bruno = estudante(11, "INF2026A14", insutec);

        lenient().when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        lenient().when(usuarioRepository.findById(3L)).thenReturn(Optional.of(coordenador));
        lenient().when(tipoRepository.findByIdAndInstituicao_Id(7L, 1L)).thenReturn(Optional.of(notas));
        lenient().when(estudanteRepository.findById(10L)).thenReturn(Optional.of(ana));
        lenient().when(estudanteRepository.findById(11L)).thenReturn(Optional.of(bruno));
        lenient().when(estudanteRepository.findAllByNumeroEstudanteIgnoreCase(anyString()))
                .thenAnswer(inv -> switch (inv.<String>getArgument(0).toUpperCase()) {
                    case "INF2026A01" -> List.of(ana);
                    case "INF2026A14" -> List.of(bruno);
                    case "OUT2026A01" -> List.of(estudante(20, "OUT2026A01", outra));
                    case "DUP01" -> List.of(estudante(30, "dup01", insutec), estudante(31, "DUP01", insutec));
                    default -> List.of();
                });
        lenient().when(documentoRepository.save(any(DocumentoEstudante.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(armazenamento.guardarPdf(any(), eq("documentos"), any())).thenAnswer(inv -> ficheiro(99));
    }

    private static Estudante estudante(long id, String numero, Instituicao inst) {
        Estudante e = new Estudante(usuario(id, "e" + id + "@x.ao", "ESTUDANTE"), numero);
        e.setId(id);
        e.setInstituicao(inst);
        return e;
    }

    private static Ficheiro ficheiro(long id) {
        Ficheiro f = new Ficheiro();
        f.setId(id);
        f.setNomeOriginal("f" + id + ".pdf");
        f.setTamanhoBytes(8L);
        return f;
    }

    private static MockMultipartFile pdf(String nome) {
        return new MockMultipartFile("ficheiros", nome, "application/pdf", "%PDF-1.4".getBytes());
    }

    private DocumentoEstudante existente(Estudante e, EstadoDocumento estado, String mensagem) {
        DocumentoEstudante d = new DocumentoEstudante();
        d.setId(50L);
        d.setEstudante(e);
        d.setTipoDocumento(notas);
        d.setFicheiro(ficheiro(1));
        d.setEstado(estado);
        d.setMensagemEstudante(mensagem);
        d.setOrigemValidacao(estado == EstadoDocumento.VALIDADO ? OrigemValidacao.ESTUDANTE : null);
        d.setValidadoEm(estado == EstadoDocumento.VALIDADO ? Instant.now() : null);
        d.setSubmetidoEm(Instant.parse("2026-10-01T10:00:00Z"));
        when(documentoRepository.findByEstudante_IdAndTipoDocumento_Id(e.getId(), 7L)).thenReturn(Optional.of(d));
        return d;
    }

    @Test
    void numeroDoFicheiro() {
        assertThat(CarregamentoDocumentoService.numeroDoFicheiro("INF2026A01.pdf")).isEqualTo("INF2026A01");
        assertThat(CarregamentoDocumentoService.numeroDoFicheiro(" inf2026a01 .PDF")).isEqualTo("INF2026A01");
        assertThat(CarregamentoDocumentoService.numeroDoFicheiro("pasta/INF2026A01.pdf")).isEqualTo("INF2026A01");
        assertThat(CarregamentoDocumentoService.numeroDoFicheiro("C:\\docs\\INF 2026 A01.pdf")).isEqualTo("INF2026A01");
    }

    @Test
    void carregarUmCriaPorConfirmarComOcorrenciaCarregado() {
        servico.carregarUm(coordenacao, 10L, 7L, pdf("qualquer.pdf"));

        ArgumentCaptor<DocumentoEstudante> c = ArgumentCaptor.forClass(DocumentoEstudante.class);
        verify(documentoRepository).save(c.capture());
        assertThat(c.getValue().getEstado()).isEqualTo(EstadoDocumento.POR_CONFIRMAR);
        assertThat(c.getValue().getEstudante()).isEqualTo(ana);
        verify(ocorrenciaRepository).save(org.mockito.ArgumentMatchers.<DocumentoOcorrencia>argThat(o ->
                o.getTipo() == TipoOcorrencia.CARREGADO && o.getAutor() == coordenador));
    }

    @Test
    void carregarUmSubstituiValidadoOuContestadoVoltaAPorConfirmar() {
        DocumentoEstudante d = existente(ana, EstadoDocumento.CONTESTADO, "A média está errada.");
        d.setContestadoEm(Instant.now());

        servico.carregarUm(coordenacao, 10L, 7L, pdf("corrigida.pdf"));

        assertThat(d.getEstado()).isEqualTo(EstadoDocumento.POR_CONFIRMAR);
        assertThat(d.getMensagemEstudante()).isNull();
        assertThat(d.getContestadoEm()).isNull();
        assertThat(d.getFicheiro().getId()).isEqualTo(99L);
        verify(ocorrenciaRepository).save(org.mockito.ArgumentMatchers.<DocumentoOcorrencia>argThat(o ->
                o.getTipo() == TipoOcorrencia.SUBSTITUIDO && "A média está errada.".equals(o.getMensagem())));
        verify(armazenamento).apagar(org.mockito.ArgumentMatchers.argThat(f -> f.getId() == 1L));

        DocumentoEstudante validado = existente(bruno, EstadoDocumento.VALIDADO, null);
        when(estudanteRepository.findById(11L)).thenReturn(Optional.of(bruno));
        servico.carregarUm(coordenacao, 11L, 7L, pdf("nova.pdf"));
        assertThat(validado.getEstado()).isEqualTo(EstadoDocumento.POR_CONFIRMAR);
        assertThat(validado.getValidadoEm()).isNull();
        assertThat(validado.getOrigemValidacao()).isNull();
    }

    @Test
    void carregarTipoNaoInstitucionalDa422() {
        notas.setOrigem(OrigemDocumento.ESTUDANTE);
        assertThatThrownBy(() -> servico.carregarUm(coordenacao, 10L, 7L, pdf("a.pdf")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só se carregam documentos de tipos emitidos pelo INSUTEC.");
        assertThatThrownBy(() -> servico.simular(coordenacao, 7L, List.of("INF2026A01.pdf")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só se carregam documentos de tipos emitidos pelo INSUTEC.");
    }

    @Test
    void carregarUmEstudanteDeOutraInstituicaoDa404() {
        when(estudanteRepository.findById(20L)).thenReturn(Optional.of(estudante(20, "OUT2026A01", outra)));
        assertThatThrownBy(() -> servico.carregarUm(coordenacao, 20L, 7L, pdf("a.pdf")))
                .isInstanceOf(com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException.class)
                .hasMessage("Estudante não encontrado.");
    }

    @Test
    void simularAssociaRepetidosESemEstudante() {
        existente(bruno, EstadoDocumento.POR_CONFIRMAR, null);

        ResultadoCarregamentoResponse r = servico.simular(coordenacao, 7L, List.of(
                "INF2026A01.pdf", "inf2026a14.PDF", "OUT2026A01.pdf", "X1.pdf", "INF2026A99.pdf",
                "INF2026A01 .pdf", "notas.docx"));

        assertThat(r.associados()).extracting(ResultadoCarregamentoResponse.Associado::ficheiro).containsExactly("inf2026a14.PDF");
        assertThat(r.associados().get(0).substitui()).isTrue();
        assertThat(r.repetidos()).containsExactly("INF2026A01.pdf", "INF2026A01 .pdf");
        assertThat(r.semEstudante()).containsExactly("OUT2026A01.pdf", "X1.pdf", "INF2026A99.pdf");
        assertThat(r.invalidos()).extracting(ResultadoCarregamentoResponse.Invalido::ficheiro).containsExactly("notas.docx");
        verify(documentoRepository, never()).save(any());
        verify(armazenamento, never()).guardarPdf(any(), any(), any());
    }

    @Test
    void simularMaisDe200Da400() {
        List<String> nomes = IntStream.range(0, 201).mapToObj(i -> "N" + i + ".pdf").toList();
        assertThatThrownBy(() -> servico.simular(coordenacao, 7L, nomes))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("reason", "Pode carregar no máximo 200 ficheiros de cada vez.");
    }

    @Test
    void carregarLoteGravaSoOsAssociados() {
        ResultadoCarregamentoResponse r = servico.carregarLote(coordenacao, 7L, List.of(
                pdf("INF2026A01.pdf"), pdf("X1.pdf"), pdf("INF2026A14.pdf")));

        assertThat(r.associados()).extracting(ResultadoCarregamentoResponse.Associado::numero)
                .containsExactly("INF2026A01", "INF2026A14");
        assertThat(r.semEstudante()).containsExactly("X1.pdf");
        verify(armazenamento, org.mockito.Mockito.times(2)).guardarPdf(any(), eq("documentos"), any());
    }

    @Test
    void carregarLoteUmInvalidoNaoImpedeOsOutros() {
        MockMultipartFile mau = pdf("INF2026A01.pdf");
        when(armazenamento.guardarPdf(eq(mau), eq("documentos"), any()))
                .thenThrow(new RegraNegocioException("Só são aceites ficheiros PDF."));

        ResultadoCarregamentoResponse r = servico.carregarLote(coordenacao, 7L, List.of(mau, pdf("INF2026A14.pdf")));

        assertThat(r.invalidos()).extracting(ResultadoCarregamentoResponse.Invalido::motivo)
                .containsExactly("Só são aceites ficheiros PDF.");
        assertThat(r.associados()).extracting(ResultadoCarregamentoResponse.Associado::numero).containsExactly("INF2026A14");
    }

    @Test
    void carregarLoteMaisDe10Da400() {
        List<org.springframework.web.multipart.MultipartFile> muitos =
                IntStream.range(0, 11).mapToObj(i -> (org.springframework.web.multipart.MultipartFile) pdf("N" + i + ".pdf")).toList();
        assertThatThrownBy(() -> servico.carregarLote(coordenacao, 7L, muitos))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("reason", "Envie no máximo 10 ficheiros de cada vez.");
    }

    @Test
    void emFaltaPedeOsEstudantesAtivosSemOTipo() {
        org.springframework.data.domain.Pageable p = org.springframework.data.domain.PageRequest.of(0, 20);
        when(estudanteRepository.semDocumentoDoTipo(1L, 7L, p))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(ana), p, 1));

        var r = servico.emFalta(coordenacao, 7L, p);

        assertThat(r.getContent()).extracting(com.insutec.gestao_estagios.documentos.dto.EstudanteSemDocumentoResponse::numeroEstudante)
                .containsExactly("INF2026A01");
    }

    @Test
    void contestadosTrazemAMensagemDoEstudante() {
        org.springframework.data.domain.Pageable p = org.springframework.data.domain.PageRequest.of(0, 20);
        DocumentoEstudante d = new DocumentoEstudante();
        d.setId(50L); d.setEstudante(ana); d.setTipoDocumento(notas); d.setFicheiro(ficheiro(1));
        d.setEstado(EstadoDocumento.CONTESTADO); d.setMensagemEstudante("A média está errada."); d.setContestadoEm(Instant.now());
        when(documentoRepository.findByEstadoAndTipoDocumento_Instituicao_IdOrderByContestadoEmAscIdAsc(EstadoDocumento.CONTESTADO, 1L, p))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(d), p, 1));

        var r = servico.contestados(coordenacao, p);

        assertThat(r.getContent().get(0).mensagem()).isEqualTo("A média está errada.");
        assertThat(r.getContent().get(0).ficheiroId()).isEqualTo(1L);
    }

    @Test
    void ocorrenciasDeDocumentoDeOutraInstituicaoDa404() {
        DocumentoEstudante d = new DocumentoEstudante();
        d.setId(60L); d.setEstudante(estudante(20, "OUT2026A01", outra));
        TipoDocumento t = tipo(9, "X", true, true, outra); d.setTipoDocumento(t);
        when(documentoRepository.findById(60L)).thenReturn(Optional.of(d));

        assertThatThrownBy(() -> servico.ocorrencias(coordenacao, 60L))
                .isInstanceOf(com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException.class)
                .hasMessage("Documento não encontrado.");
    }

    @Test
    void numeroRepetidoComMaiusculasDiferentesFicaSemEstudante() {
        ResultadoCarregamentoResponse r = servico.simular(coordenacao, 7L, List.of("DUP01.pdf", "INF2026A01.pdf"));
        assertThat(r.semEstudante()).containsExactly("DUP01.pdf");
        assertThat(r.associados()).hasSize(1);
    }

    @Test
    void erroInesperadoNumFicheiroNaoInterrompeOLote() {
        MockMultipartFile mau = pdf("INF2026A01.pdf");
        when(armazenamento.guardarPdf(eq(mau), eq("documentos"), any()))
                .thenThrow(new java.io.UncheckedIOException("disco cheio", new java.io.IOException()));

        ResultadoCarregamentoResponse r = servico.carregarLote(coordenacao, 7L, List.of(mau, pdf("INF2026A14.pdf")));

        assertThat(r.invalidos()).extracting(ResultadoCarregamentoResponse.Invalido::motivo)
                .containsExactly("Não foi possível gravar este ficheiro. Tente novamente.");
        assertThat(r.associados()).extracting(ResultadoCarregamentoResponse.Associado::numero).containsExactly("INF2026A14");
    }
}
