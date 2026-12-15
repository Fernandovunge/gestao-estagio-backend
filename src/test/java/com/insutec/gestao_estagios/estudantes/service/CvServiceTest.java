package com.insutec.gestao_estagios.estudantes.service;

import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import com.insutec.gestao_estagios.apoio.PdfDeTeste;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CvServiceTest {

    @Mock private EstudanteAtual estudanteAtual;
    @Mock private EstudanteRepository estudanteRepository;
    @Mock private ArmazenamentoFicheiros armazenamento;
    @Mock private MarcadorVetores marcador;
    @InjectMocks private CvService cvService;

    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final MockMultipartFile pdf =
            new MockMultipartFile("ficheiro", "cv.pdf", "application/pdf", PdfDeTeste.VALIDO);
    private Estudante estudante;

    @BeforeEach
    void preparar() {
        estudante = new Estudante(usuario(10, "aluno@x.ao", "ESTUDANTE"), "INF1");
        estudante.setId(10L);
        lenient().when(estudanteAtual.obter(aluno)).thenReturn(estudante);
    }

    private static Ficheiro ficheiro(long id) {
        Ficheiro f = new Ficheiro();
        f.setId(id);
        f.setNomeOriginal("cv-" + id + ".pdf");
        f.setTamanhoBytes(8L);
        return f;
    }

    @Test
    void enviarNovoCvApagaOAnterior() {
        Ficheiro antigo = ficheiro(1);
        Ficheiro novo = ficheiro(2);
        estudante.setCv(antigo);
        when(armazenamento.guardarPdf(pdf, "cv", estudante.getUsuario())).thenReturn(novo);

        assertThat(cvService.enviar(aluno, pdf).id()).isEqualTo(2L);

        assertThat(estudante.getCv()).isSameAs(novo);
        verify(armazenamento).apagar(antigo);
    }

    @Test
    void cvSemTextoSelecionavelDaOAviso() throws Exception {
        when(armazenamento.guardarPdf(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq("cv"),
                org.mockito.ArgumentMatchers.any())).thenReturn(ficheiro(2));

        assertThat(cvService.enviar(aluno, pdf).semTexto()).isTrue();
        var comTexto = new MockMultipartFile("ficheiro", "cv.pdf", "application/pdf", pdfComTexto("Programador Java"));
        assertThat(cvService.enviar(aluno, comTexto).semTexto()).isFalse();
    }

    private static byte[] pdfComTexto(String texto) throws Exception {
        try (var doc = new org.apache.pdfbox.pdmodel.PDDocument(); var saida = new java.io.ByteArrayOutputStream()) {
            var pagina = new org.apache.pdfbox.pdmodel.PDPage();
            doc.addPage(pagina);
            try (var conteudo = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, pagina)) {
                conteudo.beginText();
                conteudo.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                conteudo.newLineAtOffset(72, 700);
                conteudo.showText(texto);
                conteudo.endText();
            }
            doc.save(saida);
            return saida.toByteArray();
        }
    }

    @Test
    void primeiroCvNaoApagaNada() {
        when(armazenamento.guardarPdf(pdf, "cv", estudante.getUsuario())).thenReturn(ficheiro(2));

        cvService.enviar(aluno, pdf);

        verify(armazenamento, never()).apagar(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void descarregarSemCvLancaNaoEncontrado() {
        assertThatThrownBy(() -> cvService.descarregarMeu(aluno))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("O estudante ainda não enviou o CV.");
    }

    @Test
    void enviarMarcaVetor() {
        when(armazenamento.guardarPdf(pdf, "cv", estudante.getUsuario())).thenReturn(ficheiro(2));
        cvService.enviar(aluno, pdf);
        verify(marcador).estudante(10L);
    }

    @Test
    void apagarMarcaVetor() {
        estudante.setCv(ficheiro(1));
        cvService.apagarMeu(aluno);
        verify(marcador).estudante(10L);
    }
}
