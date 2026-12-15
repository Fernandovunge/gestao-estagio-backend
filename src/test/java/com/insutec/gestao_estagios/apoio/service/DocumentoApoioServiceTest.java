package com.insutec.gestao_estagios.apoio.service;

import com.insutec.gestao_estagios.apoio.dto.DocumentoApoioRequest;
import com.insutec.gestao_estagios.apoio.dto.DocumentoApoioResponse;
import com.insutec.gestao_estagios.apoio.entity.DocumentoApoio;
import com.insutec.gestao_estagios.apoio.repository.DocumentoApoioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import com.insutec.gestao_estagios.apoio.PdfDeTeste;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentoApoioServiceTest {

    @Mock private DocumentoApoioRepository repositorio;
    @Mock private ArmazenamentoFicheiros armazenamento;
    @Mock private ContaService contaService;
    @Mock private UsuarioAtual usuarioAtual;
    @InjectMocks private DocumentoApoioService servico;

    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");
    private final Authentication estudante = autenticacao(10, "ESTUDANTE");
    private final Authentication orientador = autenticacao(30, "ORIENTADOR");
    private final Authentication supervisor = autenticacao(20, "SUPERVISOR");
    private final MockMultipartFile pdf = new MockMultipartFile("ficheiro", "regulamento.pdf", "application/pdf", PdfDeTeste.VALIDO);

    @BeforeEach
    void preparar() {
        lenient().when(contaService.instituicaoDoAutor(any())).thenReturn(insutec);
        lenient().when(usuarioAtual.usuario(coordenacao)).thenReturn(usuario(3, "coord@x.ao", "INSTITUICAO"));
        lenient().when(repositorio.save(any(DocumentoApoio.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static Ficheiro ficheiro(long id) {
        Ficheiro f = new Ficheiro();
        f.setId(id);
        f.setNomeOriginal("f" + id + ".pdf");
        f.setTipoConteudo("application/pdf");
        f.setTamanhoBytes(8L);
        return f;
    }

    private DocumentoApoio doc(long id, boolean est, boolean ori, boolean sup, boolean ativo) {
        DocumentoApoio d = new DocumentoApoio();
        d.setId(id);
        d.setInstituicao(insutec);
        d.setTitulo("Doc " + id);
        d.setFicheiro(ficheiro(id));
        d.setParaEstudantes(est);
        d.setParaOrientadores(ori);
        d.setParaSupervisores(sup);
        d.setAtivo(ativo);
        return d;
    }

    private static DocumentoApoioRequest pedido(boolean est, boolean ori, boolean sup) {
        return new DocumentoApoioRequest("Regulamento", "Versão 2021", est, ori, sup);
    }

    @Test
    void publicarSemDestinatarioDa400() {
        assertThatThrownBy(() -> servico.publicar(pedido(false, false, false), pdf, coordenacao))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Escolha pelo menos um destinatário.");
        verify(armazenamento, never()).guardarDocumento(any(), any(), any());
    }

    @Test
    void publicarGuardaNaInstituicaoDoAutor() {
        when(armazenamento.guardarDocumento(any(), any(), any())).thenReturn(ficheiro(7));

        DocumentoApoioResponse r = servico.publicar(pedido(true, true, false), pdf, coordenacao);

        assertThat(r.titulo()).isEqualTo("Regulamento");
        assertThat(r.paraEstudantes()).isTrue();
        assertThat(r.paraSupervisores()).isFalse();
        assertThat(r.ativo()).isTrue();
        verify(armazenamento).guardarDocumento(org.mockito.ArgumentMatchers.eq(pdf), org.mockito.ArgumentMatchers.eq("apoio"), any());
    }

    @Test
    void paraMimDoEstudanteSoTrazAtivosParaEstudantes() {
        when(repositorio.findByInstituicao_IdAndAtivoTrueOrderByCriadoEmDesc(1L))
                .thenReturn(List.of(doc(1, true, false, false, true), doc(2, false, true, false, true)));

        assertThat(servico.paraMim(estudante)).extracting(DocumentoApoioResponse::id).containsExactly(1L);
    }

    @Test
    void paraMimDoOrientadorESupervisor() {
        when(repositorio.findByInstituicao_IdAndAtivoTrueOrderByCriadoEmDesc(1L))
                .thenReturn(List.of(doc(1, true, false, false, true), doc(2, false, true, false, true), doc(3, false, false, true, true)));

        assertThat(servico.paraMim(orientador)).extracting(DocumentoApoioResponse::id).containsExactly(2L);
        assertThat(servico.paraMim(supervisor)).extracting(DocumentoApoioResponse::id).containsExactly(3L);
    }

    @Test
    void ficheiroRetiradoParaDestinatarioDa404() {
        when(repositorio.findByIdAndInstituicao_Id(1L, 1L)).thenReturn(Optional.of(doc(1, true, false, false, false)));
        assertThatThrownBy(() -> servico.ficheiro(1L, estudante)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void ficheiroNaoDestinadoDa404() {
        when(repositorio.findByIdAndInstituicao_Id(1L, 1L)).thenReturn(Optional.of(doc(1, false, true, false, true)));
        assertThatThrownBy(() -> servico.ficheiro(1L, estudante)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void destinatarioAbreOFicheiro() {
        DocumentoApoio d = doc(1, true, false, false, true);
        when(repositorio.findByIdAndInstituicao_Id(1L, 1L)).thenReturn(Optional.of(d));
        when(armazenamento.ler(d.getFicheiro())).thenReturn(new ByteArrayResource(new byte[1]));
        assertThat(servico.ficheiro(1L, estudante).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void coordenacaoVeTambemOsRetirados() {
        when(repositorio.findByInstituicao_IdOrderByCriadoEmDesc(1L))
                .thenReturn(List.of(doc(1, true, false, false, true), doc(2, true, false, false, false)));
        assertThat(servico.listarTodos(coordenacao)).hasSize(2);
    }

    @Test
    void substituirFicheiroApagaOAnterior() {
        DocumentoApoio d = doc(1, true, false, false, true);
        Ficheiro antigo = d.getFicheiro();
        when(repositorio.findByIdAndInstituicao_Id(1L, 1L)).thenReturn(Optional.of(d));
        when(armazenamento.guardarDocumento(any(), any(), any())).thenReturn(ficheiro(9));

        servico.substituirFicheiro(1L, pdf, coordenacao);

        assertThat(d.getFicheiro().getId()).isEqualTo(9L);
        verify(armazenamento).apagar(antigo);
    }

    @Test
    void editarMudaDestinatarios() {
        DocumentoApoio d = doc(1, true, false, false, true);
        when(repositorio.findByIdAndInstituicao_Id(1L, 1L)).thenReturn(Optional.of(d));

        servico.editar(1L, pedido(false, false, true), coordenacao);

        assertThat(d.isParaEstudantes()).isFalse();
        assertThat(d.isParaSupervisores()).isTrue();
        assertThat(d.getDescricao()).isEqualTo("Versão 2021");
    }

    @Test
    void retirarERepor() {
        DocumentoApoio d = doc(1, true, false, false, true);
        when(repositorio.findByIdAndInstituicao_Id(1L, 1L)).thenReturn(Optional.of(d));
        servico.retirar(1L, coordenacao);
        assertThat(d.isAtivo()).isFalse();
        servico.repor(1L, coordenacao);
        assertThat(d.isAtivo()).isTrue();
    }

    @Test
    void coordenacaoAbreUmRetirado() {
        DocumentoApoio d = doc(1, true, false, false, false);
        when(repositorio.findByIdAndInstituicao_Id(1L, 1L)).thenReturn(Optional.of(d));
        when(armazenamento.ler(d.getFicheiro())).thenReturn(new ByteArrayResource(new byte[1]));
        assertThat(servico.ficheiro(1L, coordenacao).getStatusCode().value()).isEqualTo(200);
    }
}
