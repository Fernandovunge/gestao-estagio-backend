package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.DocumentoResponse;
import com.insutec.gestao_estagios.documentos.dto.DocumentoSituacaoResponse;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemValidacao;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.documentos.repository.TipoDocumentoRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.*;
import static com.insutec.gestao_estagios.documentos.service.TipoDocumentoServiceTest.tipo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentoEstudanteServiceTest {

    @Mock private DocumentoEstudanteRepository documentoRepository;
    @Mock private TipoDocumentoRepository tipoRepository;
    @Mock private EstudanteAtual estudanteAtual;
    @Mock private EstudanteRepository estudanteRepository;
    @Mock private ArmazenamentoFicheiros armazenamento;
    @Mock private com.insutec.gestao_estagios.estagios.repository.EstagioRepository estagioRepository;
    @Mock private com.insutec.gestao_estagios.documentos.repository.DocumentoOcorrenciaRepository ocorrenciaRepository;
    @InjectMocks private DocumentoEstudanteService servico;

    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final MockMultipartFile pdf =
            new MockMultipartFile("ficheiro", "decl.pdf", "application/pdf", "%PDF-1.4".getBytes());
    private Estudante estudante;
    private TipoDocumento frequencia;

    @BeforeEach
    void preparar() {
        estudante = new Estudante(usuario(10, "aluno@x.ao", "ESTUDANTE"), "INF1");
        estudante.setId(10L);
        estudante.setInstituicao(insutec);
        frequencia = tipo(5, "Declaração de frequência", true, true, insutec);

        lenient().when(estudanteAtual.obter(aluno)).thenReturn(estudante);
        lenient().when(tipoRepository.findByIdAndInstituicao_Id(5L, 1L)).thenReturn(Optional.of(frequencia));
        lenient().when(documentoRepository.save(any(DocumentoEstudante.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private static Ficheiro ficheiro(long id) {
        Ficheiro f = new Ficheiro();
        f.setId(id);
        f.setNomeOriginal("f" + id + ".pdf");
        f.setTamanhoBytes(8L);
        return f;
    }

    private DocumentoEstudante documentoExistente(EstadoDocumento estado, Ficheiro ficheiro) {
        DocumentoEstudante doc = new DocumentoEstudante();
        doc.setId(50L);
        doc.setEstudante(estudante);
        doc.setTipoDocumento(frequencia);
        doc.setFicheiro(ficheiro);
        doc.setEstado(estado);
        doc.setSubmetidoEm(Instant.parse("2026-01-01T10:00:00Z"));
        when(documentoRepository.findByEstudante_IdAndTipoDocumento_Id(10L, 5L)).thenReturn(Optional.of(doc));
        return doc;
    }

    @Test
    void enviarPrimeiraVezFicaPendente() {
        when(documentoRepository.findByEstudante_IdAndTipoDocumento_Id(10L, 5L)).thenReturn(Optional.empty());
        when(armazenamento.guardarPdf(pdf, "documentos", estudante.getUsuario())).thenReturn(ficheiro(1));

        DocumentoResponse resposta = servico.enviar(aluno, 5L, pdf);

        assertThat(resposta.estado()).isEqualTo(EstadoDocumento.PENDENTE);
        assertThat(resposta.tipoNome()).isEqualTo("Declaração de frequência");
        assertThat(resposta.submetidoEm()).isNotNull();
    }

    @Test
    void reenviarRejeitadoVoltaAPendenteELimpaValidacao() {
        Ficheiro antigo = ficheiro(1);
        DocumentoEstudante doc = documentoExistente(EstadoDocumento.REJEITADO, antigo);
        doc.setMotivoRejeicao("Documento ilegível, envie outra vez.");
        doc.setValidadoPor(usuario(3, "coord@x.ao", "INSTITUICAO"));
        doc.setValidadoEm(Instant.now());
        doc.setOrigemValidacao(OrigemValidacao.MANUAL);
        when(armazenamento.guardarPdf(pdf, "documentos", estudante.getUsuario())).thenReturn(ficheiro(2));

        servico.enviar(aluno, 5L, pdf);

        assertThat(doc.getEstado()).isEqualTo(EstadoDocumento.PENDENTE);
        assertThat(doc.getMotivoRejeicao()).isNull();
        assertThat(doc.getValidadoPor()).isNull();
        assertThat(doc.getValidadoEm()).isNull();
        assertThat(doc.getOrigemValidacao()).isNull();
        assertThat(doc.getFicheiro().getId()).isEqualTo(2L);
        assertThat(doc.getSubmetidoEm()).isAfter(Instant.parse("2026-01-01T10:00:00Z"));
        verify(armazenamento).apagar(antigo);
    }

    @Test
    void enviarSobreValidadoLancaRegraNegocio() {
        documentoExistente(EstadoDocumento.VALIDADO, ficheiro(1));

        assertThatThrownBy(() -> servico.enviar(aluno, 5L, pdf))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Este documento já foi validado e não pode ser alterado. Contacte a coordenação.");
        verify(armazenamento, never()).guardarPdf(any(), any(), any());
    }

    @Test
    void apagarValidadoLancaRegraNegocio() {
        documentoExistente(EstadoDocumento.VALIDADO, ficheiro(1));

        assertThatThrownBy(() -> servico.apagar(aluno, 5L))
                .isInstanceOf(RegraNegocioException.class);
        verify(documentoRepository, never()).delete(any());
    }

    @Test
    void apagarPendenteRemoveDocumentoEFicheiro() {
        Ficheiro f = ficheiro(1);
        DocumentoEstudante doc = documentoExistente(EstadoDocumento.PENDENTE, f);

        servico.apagar(aluno, 5L);

        verify(documentoRepository).delete(doc);
        verify(armazenamento).apagar(f);
    }

    @Test
    void enviarParaTipoInativoLancaRegraNegocio() {
        frequencia.setAtivo(false);

        assertThatThrownBy(() -> servico.enviar(aluno, 5L, pdf))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O tipo de documento não existe ou está inativo.");
    }

    @Test
    void listarMeusMostraTiposAtivosMesmoSemDocumento() {
        TipoDocumento notas = tipo(6, "Declaração com notas", false, true, insutec);
        when(tipoRepository.findByInstituicao_IdAndAtivoTrueOrderByNome(1L)).thenReturn(List.of(frequencia, notas));
        DocumentoEstudante doc = new DocumentoEstudante();
        doc.setId(50L);
        doc.setTipoDocumento(frequencia);
        doc.setFicheiro(ficheiro(1));
        doc.setEstado(EstadoDocumento.PENDENTE);
        when(documentoRepository.findByEstudante_Id(10L)).thenReturn(List.of(doc));

        List<DocumentoSituacaoResponse> lista = servico.listarMeus(aluno);

        assertThat(lista).extracting(DocumentoSituacaoResponse::tipoNome)
                .containsExactly("Declaração de frequência", "Declaração com notas");
        assertThat(lista.get(0).documento().estado()).isEqualTo(EstadoDocumento.PENDENTE);
        assertThat(lista.get(1).documento()).isNull();
        assertThat(lista.get(1).obrigatorio()).isFalse();
    }

    // ---- Fase 3: tipos sem validação e documentos do INSUTEC ----

    private static final String MSG_INSTITUCIONAL = "Este documento é emitido pelo INSUTEC e só a coordenação o pode alterar.";
    private static final String MSG_NAO_ESPERA = "Este documento não está à espera da sua confirmação.";

    private void semValidacao() {
        frequencia.setExigeValidacao(false);
    }

    private void institucional() {
        frequencia.setOrigem(com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO);
        frequencia.setExigeValidacao(false);
    }

    @Test
    void enviarTipoSemValidacaoFicaValidadoDispensado() {
        semValidacao();
        when(armazenamento.guardarPdf(pdf, "documentos", estudante.getUsuario())).thenReturn(ficheiro(1));

        servico.enviar(aluno, 5L, pdf);

        org.mockito.ArgumentCaptor<DocumentoEstudante> c = org.mockito.ArgumentCaptor.forClass(DocumentoEstudante.class);
        verify(documentoRepository).save(c.capture());
        assertThat(c.getValue().getEstado()).isEqualTo(EstadoDocumento.VALIDADO);
        assertThat(c.getValue().getOrigemValidacao()).isEqualTo(com.insutec.gestao_estagios.documentos.entity.OrigemValidacao.DISPENSADA);
        assertThat(c.getValue().getValidadoEm()).isNotNull();
        assertThat(c.getValue().getValidadoPor()).isNull();
    }

    @Test
    void substituirTipoSemValidacaoJaValidadoPermite() {
        semValidacao();
        documentoExistente(EstadoDocumento.VALIDADO, ficheiro(1));
        when(armazenamento.guardarPdf(pdf, "documentos", estudante.getUsuario())).thenReturn(ficheiro(2));

        servico.enviar(aluno, 5L, pdf);

        verify(armazenamento).apagar(org.mockito.ArgumentMatchers.argThat(f -> f.getId() == 1L));
    }

    @Test
    void apagarTipoSemValidacaoPermite() {
        semValidacao();
        DocumentoEstudante doc = documentoExistente(EstadoDocumento.VALIDADO, ficheiro(1));

        servico.apagar(aluno, 5L);

        verify(documentoRepository).delete(doc);
    }

    @Test
    void substituirTipoSemValidacaoComEstagioDa422() {
        semValidacao();
        documentoExistente(EstadoDocumento.VALIDADO, ficheiro(1));
        when(estagioRepository.existsByEstudante_IdAndEstadoNot(10L,
                com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.INTERROMPIDO)).thenReturn(true);

        assertThatThrownBy(() -> servico.enviar(aluno, 5L, pdf))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Já tem um estágio; contacte a coordenação para alterar este documento.");
        verify(armazenamento, never()).guardarPdf(any(), any(), any());
    }

    @Test
    void enviarTipoInstitucionalDa422() {
        institucional();
        assertThatThrownBy(() -> servico.enviar(aluno, 5L, pdf))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MSG_INSTITUCIONAL);
        verify(armazenamento, never()).guardarPdf(any(), any(), any());
    }

    @Test
    void apagarTipoInstitucionalDa422() {
        institucional();
        documentoExistente(EstadoDocumento.POR_CONFIRMAR, ficheiro(1));
        assertThatThrownBy(() -> servico.apagar(aluno, 5L))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MSG_INSTITUCIONAL);
    }

    @Test
    void confirmarPorConfirmarFicaValidadoPeloEstudante() {
        institucional();
        DocumentoEstudante doc = documentoExistente(EstadoDocumento.POR_CONFIRMAR, ficheiro(1));

        servico.confirmar(aluno, 5L, 1L);

        assertThat(doc.getEstado()).isEqualTo(EstadoDocumento.VALIDADO);
        assertThat(doc.getOrigemValidacao()).isEqualTo(com.insutec.gestao_estagios.documentos.entity.OrigemValidacao.ESTUDANTE);
        assertThat(doc.getValidadoEm()).isNotNull();
        assertThat(doc.getValidadoPor()).isEqualTo(estudante.getUsuario());
        verify(ocorrenciaRepository).save(org.mockito.ArgumentMatchers.argThat(o ->
                o.getTipo() == com.insutec.gestao_estagios.documentos.entity.TipoOcorrencia.CONFIRMADO));
    }

    @Test
    void relatarPorConfirmarFicaContestadoComMensagem() {
        institucional();
        DocumentoEstudante doc = documentoExistente(EstadoDocumento.POR_CONFIRMAR, ficheiro(1));

        servico.relatar(aluno, 5L, 1L, "  A média está errada.  ");

        assertThat(doc.getEstado()).isEqualTo(EstadoDocumento.CONTESTADO);
        assertThat(doc.getMensagemEstudante()).isEqualTo("A média está errada.");
        assertThat(doc.getContestadoEm()).isNotNull();
        verify(ocorrenciaRepository).save(org.mockito.ArgumentMatchers.argThat(o ->
                o.getTipo() == com.insutec.gestao_estagios.documentos.entity.TipoOcorrencia.CONTESTADO
                        && "A média está errada.".equals(o.getMensagem())));
    }

    @Test
    void confirmarForaDePorConfirmarDa422() {
        institucional();
        documentoExistente(EstadoDocumento.CONTESTADO, ficheiro(1));
        assertThatThrownBy(() -> servico.confirmar(aluno, 5L, 1L))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MSG_NAO_ESPERA);
    }

    @Test
    void relatarForaDePorConfirmarDa422() {
        institucional();
        documentoExistente(EstadoDocumento.VALIDADO, ficheiro(1));
        assertThatThrownBy(() -> servico.relatar(aluno, 5L, 1L, "Erro"))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MSG_NAO_ESPERA);
    }

    @Test
    void confirmarTipoQueNaoEInstitucionalDa422() {
        documentoExistente(EstadoDocumento.PENDENTE, ficheiro(1));
        assertThatThrownBy(() -> servico.confirmar(aluno, 5L, 1L))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MSG_NAO_ESPERA);
    }

    @Test
    void confirmarFicheiroQueJaFoiSubstituidoDa422() {
        institucional();
        DocumentoEstudante doc = documentoExistente(EstadoDocumento.POR_CONFIRMAR, ficheiro(2));
        assertThatThrownBy(() -> servico.confirmar(aluno, 5L, 1L))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O documento foi substituído entretanto. Abra-o novamente.");
        assertThatThrownBy(() -> servico.relatar(aluno, 5L, 1L, "Erro"))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O documento foi substituído entretanto. Abra-o novamente.");
        assertThat(doc.getEstado()).isEqualTo(EstadoDocumento.POR_CONFIRMAR);
    }
}
