package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.dto.DocumentoVisivelResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.candidaturas.service.Cenario.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentosCandidatoServiceTest {

    @Mock private CandidaturaRepository candidaturaRepository;
    @Mock private DocumentoEstudanteRepository documentoRepository;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;
    @Mock private ArmazenamentoFicheiros armazenamento;

    private DocumentosCandidatoService servico;
    private final Authentication rh = autenticacao(20, "EMPRESA");
    private Estudante estudante;

    @BeforeEach
    void preparar() {
        AcessoCandidatura acesso = new AcessoCandidatura(candidaturaRepository, empresaAtual,
                new UsuarioAtual(usuarioRepository), contaService);
        servico = new DocumentosCandidatoService(acesso, documentoRepository, armazenamento);
        estudante = estudante(10);
        Candidatura c = candidatura(1, vaga(5, empresa(3), 1), estudante, EstadoCandidatura.SUBMETIDA);
        lenient().when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(c));
        lenient().when(empresaAtual.obter(rh)).thenReturn(empresa(3));
        lenient().when(armazenamento.ler(any())).thenReturn(new ByteArrayResource(new byte[]{1}));
    }

    private DocumentoEstudante doc(long id, Estudante dono, String tipoNome, boolean visivel, boolean ativo,
                                   EstadoDocumento estado) {
        TipoDocumento tipo = new TipoDocumento();
        tipo.setId(id + 100);
        tipo.setNome(tipoNome);
        tipo.setVisivelParaEmpresa(visivel);
        tipo.setAtivo(ativo);
        DocumentoEstudante d = new DocumentoEstudante();
        d.setId(id);
        d.setEstudante(dono);
        d.setTipoDocumento(tipo);
        d.setEstado(estado);
        d.setSubmetidoEm(Instant.parse("2026-10-01T10:00:00Z"));
        Ficheiro f = new Ficheiro();
        f.setNomeOriginal("d" + id + ".pdf");
        d.setFicheiro(f);
        lenient().when(documentoRepository.findById(id)).thenReturn(Optional.of(d));
        return d;
    }

    @Test
    void listaSoTiposAtivosEVisiveisNaoRejeitados() {
        List<DocumentoEstudante> documentos = List.of(
                doc(1, estudante, "Declaração com notas", true, true, EstadoDocumento.VALIDADO),
                doc(2, estudante, "Declaração de frequência", true, true, EstadoDocumento.PENDENTE),
                doc(3, estudante, "BI", false, true, EstadoDocumento.VALIDADO),
                doc(4, estudante, "Antigo", true, false, EstadoDocumento.VALIDADO),
                doc(5, estudante, "Carta", true, true, EstadoDocumento.REJEITADO));
        when(documentoRepository.findByEstudante_Id(10L)).thenReturn(documentos);

        List<DocumentoVisivelResponse> lista = servico.listar(1L, rh);

        assertThat(lista).extracting(DocumentoVisivelResponse::tipoNome)
                .containsExactly("Declaração com notas", "Declaração de frequência");
        assertThat(lista.get(1).estado()).isEqualTo(EstadoDocumento.PENDENTE);
    }

    @Test
    void naoMostraDocumentosDoInsutecQueOEstudanteAindaNaoConfirmouEIndicaAOrigem() {
        DocumentoEstudante confirmado = doc(6, estudante, "Declaração com notas", true, true, EstadoDocumento.VALIDADO);
        confirmado.getTipoDocumento().setOrigem(com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO);
        DocumentoEstudante porConfirmar = doc(7, estudante, "Declaração de frequência", true, true, EstadoDocumento.POR_CONFIRMAR);
        DocumentoEstudante contestado = doc(8, estudante, "Outra declaração", true, true, EstadoDocumento.CONTESTADO);
        when(documentoRepository.findByEstudante_Id(10L)).thenReturn(List.of(confirmado, porConfirmar, contestado));

        List<DocumentoVisivelResponse> lista = servico.listar(1L, rh);

        assertThat(lista).extracting(DocumentoVisivelResponse::tipoNome).containsExactly("Declaração com notas");
        assertThat(lista.get(0).origem()).isEqualTo(com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO);
    }

    @Test
    void ficheiroDeDocumentoPorConfirmarDa404() {
        doc(7, estudante, "Declaração de frequência", true, true, EstadoDocumento.POR_CONFIRMAR);
        assertThatThrownBy(() -> servico.descarregar(1L, 7L, rh))
                .isInstanceOf(com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException.class);
    }

    @Test
    void ficheiroDeDocumentoVisivelEhDevolvido() {
        doc(1, estudante, "Declaração com notas", true, true, EstadoDocumento.VALIDADO);

        assertThat(servico.descarregar(1L, 1L, rh).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void ficheiroDeDocumentoNaoVisivelDa404() {
        doc(3, estudante, "BI", false, true, EstadoDocumento.VALIDADO);

        assertThatThrownBy(() -> servico.descarregar(1L, 3L, rh))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Documento não encontrado.");
    }

    @Test
    void ficheiroDeDocumentoDeOutroEstudanteDa404() {
        doc(7, estudante(11), "Declaração com notas", true, true, EstadoDocumento.VALIDADO);

        assertThatThrownBy(() -> servico.descarregar(1L, 7L, rh))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void empresaDeForaRecebe404() {
        when(empresaAtual.obter(rh)).thenReturn(empresa(99));

        assertThatThrownBy(() -> servico.listar(1L, rh)).isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
