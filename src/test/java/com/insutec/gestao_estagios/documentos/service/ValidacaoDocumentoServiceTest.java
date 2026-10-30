package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.RejeitarDocumentoRequest;
import com.insutec.gestao_estagios.documentos.dto.ResultadoLoteResponse;
import com.insutec.gestao_estagios.documentos.dto.ValidarLoteRequest;
import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.OrigemValidacao;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.*;
import static com.insutec.gestao_estagios.documentos.service.TipoDocumentoServiceTest.tipo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ValidacaoDocumentoServiceTest {

    @Mock private DocumentoEstudanteRepository documentoRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;
    @Mock private ArmazenamentoFicheiros armazenamento;

    private ValidacaoDocumentoService servico;
    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");
    private final Usuario coordenador = usuario(3, "coord@x.ao", "INSTITUICAO");
    private TipoDocumento tipo;

    @BeforeEach
    void preparar() {
        servico = new ValidacaoDocumentoService(documentoRepository, contaService,
                new UsuarioAtual(usuarioRepository), armazenamento);
        tipo = tipo(5, "Declaração de frequência", true, true, insutec);
        lenient().when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        lenient().when(usuarioRepository.findById(3L)).thenReturn(Optional.of(coordenador));
        lenient().when(documentoRepository.findById(anyLong())).thenReturn(Optional.empty());
    }

    private DocumentoEstudante doc(long id, EstadoDocumento estado, TipoDocumento tipoDoc) {
        DocumentoEstudante d = new DocumentoEstudante();
        d.setId(id);
        d.setEstado(estado);
        d.setTipoDocumento(tipoDoc);
        Ficheiro f = new Ficheiro();
        f.setId(id * 10);   // ficheiro que a coordenação abriu
        d.setFicheiro(f);
        lenient().when(documentoRepository.findById(id)).thenReturn(Optional.of(d));
        return d;
    }

    private static ValidarLoteRequest lote(long... ids) {
        return new ValidarLoteRequest(java.util.Arrays.stream(ids)
                .mapToObj(id -> new ValidarLoteRequest.Item(id, id * 10)).toList());
    }

    private static RejeitarDocumentoRequest rejeicao(String motivo, long ficheiroId) {
        return new RejeitarDocumentoRequest(motivo, ficheiroId);
    }

    @Test
    void validarLoteIgnoraDocumentoSubstituidoDepoisDeAberto() {
        DocumentoEstudante d = doc(1, EstadoDocumento.PENDENTE, tipo);
        d.getFicheiro().setId(77L);   // o estudante reenviou outro PDF

        ResultadoLoteResponse resultado = servico.validarLote(lote(1), coordenacao);

        assertThat(resultado.validados()).isZero();
        assertThat(resultado.ignorados()).extracting(ResultadoLoteResponse.Ignorado::motivo)
                .containsExactly("O documento foi substituído entretanto. Abra-o novamente.");
        assertThat(d.getEstado()).isEqualTo(EstadoDocumento.PENDENTE);
    }

    @Test
    void rejeitarDocumentoSubstituidoLancaRegraNegocio() {
        DocumentoEstudante d = doc(1, EstadoDocumento.PENDENTE, tipo);
        d.getFicheiro().setId(77L);

        assertThatThrownBy(() -> servico.rejeitar(1L,
                rejeicao("Documento ilegível, envie outra vez.", 10L), coordenacao))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O documento foi substituído entretanto. Abra-o novamente.");
    }

    @Test
    void validarLoteComIdsMistos() {
        DocumentoEstudante pendente = doc(1, EstadoDocumento.PENDENTE, tipo);
        doc(2, EstadoDocumento.VALIDADO, tipo);
        doc(3, EstadoDocumento.REJEITADO, tipo);

        ResultadoLoteResponse resultado = servico.validarLote(
                lote(1, 1, 2, 3, 99), coordenacao);

        assertThat(resultado.validados()).isEqualTo(1);
        assertThat(resultado.ignorados())
                .extracting(ResultadoLoteResponse.Ignorado::id, ResultadoLoteResponse.Ignorado::motivo)
                .containsExactly(
                        tuple(2L, "O documento já está validado."),
                        tuple(3L, "O documento está rejeitado."),
                        tuple(99L, "Documento não encontrado."));
        assertThat(pendente.getEstado()).isEqualTo(EstadoDocumento.VALIDADO);
        assertThat(pendente.getOrigemValidacao()).isEqualTo(OrigemValidacao.MANUAL);
        assertThat(pendente.getValidadoPor()).isSameAs(coordenador);
        assertThat(pendente.getValidadoEm()).isNotNull();
    }

    @Test
    void validarLoteIgnoraDocumentoDeOutraInstituicao() {
        doc(1, EstadoDocumento.PENDENTE, tipo(9, "X", true, true, instituicao(2, "OUTRA")));

        ResultadoLoteResponse resultado = servico.validarLote(lote(1), coordenacao);

        assertThat(resultado.validados()).isZero();
        assertThat(resultado.ignorados()).extracting(ResultadoLoteResponse.Ignorado::motivo)
                .containsExactly("Documento não encontrado.");
    }

    @Test
    void rejeitarDeclaracaoDoInsutecDa422() {
        tipo.setOrigem(com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO);
        DocumentoEstudante d = doc(1, EstadoDocumento.CONTESTADO, tipo);

        assertThatThrownBy(() -> servico.rejeitar(1L, rejeicao("Errado", 10L), coordenacao))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("As declarações do INSUTEC não se rejeitam: carregue o PDF corrigido.");
        assertThat(d.getEstado()).isEqualTo(EstadoDocumento.CONTESTADO);
    }

    @Test
    void validarLoteIgnoraDeclaracoesDoInsutecComMotivo() {
        doc(1, EstadoDocumento.POR_CONFIRMAR, tipo);
        doc(2, EstadoDocumento.CONTESTADO, tipo);

        ResultadoLoteResponse r = servico.validarLote(lote(1, 1, 2), coordenacao);

        assertThat(r.validados()).isZero();
        assertThat(r.ignorados()).extracting(ResultadoLoteResponse.Ignorado::motivo).containsExactly(
                "O documento é emitido pelo INSUTEC e é confirmado pelo estudante.",
                "O documento é emitido pelo INSUTEC e é confirmado pelo estudante.");
    }

    @Test
    void rejeitarPendenteGuardaMotivo() {
        DocumentoEstudante d = doc(1, EstadoDocumento.PENDENTE, tipo);

        servico.rejeitar(1L, rejeicao("  Documento ilegível, envie outra vez. ", 10L), coordenacao);

        assertThat(d.getEstado()).isEqualTo(EstadoDocumento.REJEITADO);
        assertThat(d.getMotivoRejeicao()).isEqualTo("Documento ilegível, envie outra vez.");
        assertThat(d.getValidadoPor()).isSameAs(coordenador);
        assertThat(d.getOrigemValidacao()).isEqualTo(OrigemValidacao.MANUAL);
    }

    @Test
    void rejeitarValidadoTambemEhPermitido() {
        DocumentoEstudante d = doc(1, EstadoDocumento.VALIDADO, tipo);

        servico.rejeitar(1L, rejeicao("Validado por engano, reenvie.", 10L), coordenacao);

        assertThat(d.getEstado()).isEqualTo(EstadoDocumento.REJEITADO);
    }

    @Test
    void rejeitarDeOutraInstituicaoLancaNaoEncontrado() {
        doc(1, EstadoDocumento.PENDENTE, tipo(9, "X", true, true, instituicao(2, "OUTRA")));

        assertThatThrownBy(() -> servico.rejeitar(1L,
                rejeicao("Motivo suficientemente longo.", 10L), coordenacao))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
