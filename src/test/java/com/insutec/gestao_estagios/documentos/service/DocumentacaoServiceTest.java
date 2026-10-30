package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.documentos.repository.TipoDocumentoRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.documentos.service.TipoDocumentoServiceTest.tipo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class DocumentacaoServiceTest {

    @Mock private TipoDocumentoRepository tipoRepository;
    @Mock private DocumentoEstudanteRepository documentoRepository;
    @Mock private EstudanteRepository estudanteRepository;
    @InjectMocks private DocumentacaoService documentacaoService;

    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final List<TipoDocumento> tiposAtivos = new ArrayList<>();
    private final List<DocumentoEstudante> documentos = new ArrayList<>();
    private TipoDocumento frequencia;
    private TipoDocumento notas;
    private TipoDocumento cartaOpcional;

    @BeforeEach
    void preparar() {
        Estudante estudante = new Estudante(usuario(10, "a@x.ao", "ESTUDANTE"), "INF1");
        estudante.setId(10L);
        estudante.setInstituicao(insutec);
        frequencia = tipo(1, "Declaração de frequência", true, true, insutec);
        notas = tipo(2, "Declaração com notas", true, true, insutec);
        cartaOpcional = tipo(3, "Carta de recomendação", false, true, insutec);

        lenient().when(estudanteRepository.findById(10L)).thenReturn(Optional.of(estudante));
        lenient().when(tipoRepository.findByInstituicao_IdAndAtivoTrueOrderByNome(1L)).thenReturn(tiposAtivos);
        lenient().when(documentoRepository.findByEstudante_Id(10L)).thenReturn(documentos);
    }

    private void entregue(TipoDocumento tipo, EstadoDocumento estado) {
        DocumentoEstudante d = new DocumentoEstudante();
        d.setTipoDocumento(tipo);
        d.setEstado(estado);
        documentos.add(d);
    }

    @Test
    void semTiposObrigatoriosPodeCandidatarEEstaValidado() {
        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isTrue();
        assertThat(s.documentosValidados()).isTrue();
        assertThat(s.obrigatoriosEmFalta()).isEmpty();
    }

    @Test
    void obrigatorioEmFaltaImpedeCandidatura() {
        tiposAtivos.addAll(List.of(frequencia, notas));
        entregue(frequencia, EstadoDocumento.VALIDADO);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isFalse();
        assertThat(s.documentosValidados()).isFalse();
        assertThat(s.obrigatoriosEmFalta()).containsExactly("Declaração com notas");
    }

    @Test
    void obrigatorioPendentePermiteCandidaturaMasNaoEstaValidado() {
        tiposAtivos.add(frequencia);
        entregue(frequencia, EstadoDocumento.PENDENTE);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isTrue();
        assertThat(s.documentosValidados()).isFalse();
        assertThat(s.pendentes()).containsExactly("Declaração de frequência");
    }

    @Test
    void obrigatorioRejeitadoImpedeCandidatura() {
        tiposAtivos.add(frequencia);
        entregue(frequencia, EstadoDocumento.REJEITADO);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isFalse();
        assertThat(s.rejeitados()).containsExactly("Declaração de frequência");
    }

    @Test
    void todosObrigatoriosValidadosEstaValidado() {
        tiposAtivos.addAll(List.of(frequencia, notas, cartaOpcional));
        entregue(frequencia, EstadoDocumento.VALIDADO);
        entregue(notas, EstadoDocumento.VALIDADO);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isTrue();
        assertThat(s.documentosValidados()).isTrue();
    }

    @Test
    void tipoObrigatorioDesativadoDeixaDeContar() {
        // "notas" está desativado: não aparece na lista de tipos ativos.
        tiposAtivos.add(frequencia);
        entregue(frequencia, EstadoDocumento.VALIDADO);
        entregue(notas, EstadoDocumento.REJEITADO);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isTrue();
        assertThat(s.documentosValidados()).isTrue();
        assertThat(s.rejeitados()).isEmpty();
    }

    @Test
    void opcionalRejeitadoNaoImpedeCandidatura() {
        tiposAtivos.addAll(List.of(frequencia, cartaOpcional));
        entregue(frequencia, EstadoDocumento.PENDENTE);
        entregue(cartaOpcional, EstadoDocumento.REJEITADO);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isTrue();
        assertThat(s.rejeitados()).containsExactly("Carta de recomendação");
    }

    // ---- Fase 3 ----

    private void doInsutec(TipoDocumento t) {
        t.setOrigem(com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO);
        t.setExigeValidacao(false);
    }

    @Test
    void institucionalPorConfirmarNaoDeixaCandidatar() {
        doInsutec(notas);
        tiposAtivos.addAll(List.of(frequencia, notas));
        entregue(frequencia, EstadoDocumento.PENDENTE);
        entregue(notas, EstadoDocumento.POR_CONFIRMAR);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isFalse();
        assertThat(s.porConfirmar()).containsExactly("Declaração com notas");
        assertThat(s.obrigatoriosEmFalta()).isEmpty();
        assertThat(s.documentosValidados()).isFalse();
    }

    @Test
    void institucionalContestadoNaoDeixaCandidatarEFicaEmPorConfirmar() {
        doInsutec(notas);
        tiposAtivos.add(notas);
        entregue(notas, EstadoDocumento.CONTESTADO);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isFalse();
        assertThat(s.porConfirmar()).containsExactly("Declaração com notas");
    }

    @Test
    void institucionalConfirmadoContaComoValidado() {
        doInsutec(notas);
        tiposAtivos.add(notas);
        entregue(notas, EstadoDocumento.VALIDADO);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isTrue();
        assertThat(s.documentosValidados()).isTrue();
        assertThat(s.porConfirmar()).isEmpty();
    }

    @Test
    void estudanteSemValidacaoContaParaComecarEstagio() {
        frequencia.setExigeValidacao(false);
        tiposAtivos.add(frequencia);
        entregue(frequencia, EstadoDocumento.VALIDADO);

        SituacaoDocumental s = documentacaoService.situacao(10L);

        assertThat(s.podeCandidatar()).isTrue();
        assertThat(s.documentosValidados()).isTrue();
    }
}
