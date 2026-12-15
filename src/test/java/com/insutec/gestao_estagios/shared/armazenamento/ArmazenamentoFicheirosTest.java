package com.insutec.gestao_estagios.shared.armazenamento;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import com.insutec.gestao_estagios.apoio.PdfDeTeste;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ArmazenamentoFicheirosTest {

    @TempDir Path raiz;
    @Mock FicheiroRepository ficheiroRepository;

    private ArmazenamentoFicheiros armazenamento;
    private final Usuario dono = usuario(10, "aluno@x.ao", "ESTUDANTE");
    private final MockMultipartFile pdf = new MockMultipartFile(
            "ficheiro", "meu cv.pdf", "application/pdf", ValidadorPdfTest.PDF);

    @BeforeEach
    void preparar() {
        armazenamento = new ArmazenamentoFicheiros(raiz.toString(), ficheiroRepository);
        lenient().when(ficheiroRepository.save(any(Ficheiro.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void guardarPdfGravaDentroDaRaizComHashCorreto() throws Exception {
        Ficheiro ficheiro = armazenamento.guardarPdf(pdf, "cv", dono);

        Path gravado = raiz.resolve(ficheiro.getCaminhoRelativo());
        assertThat(gravado.normalize()).startsWith(raiz);
        assertThat(Files.readAllBytes(gravado)).isEqualTo(ValidadorPdfTest.PDF);
        assertThat(ficheiro.getCaminhoRelativo()).startsWith("cv/").endsWith(".pdf");
        assertThat(ficheiro.getNomeOriginal()).isEqualTo("meu cv.pdf");
        assertThat(ficheiro.getTamanhoBytes()).isEqualTo(ValidadorPdfTest.PDF.length);
        assertThat(ficheiro.getDono()).isSameAs(dono);

        String esperado = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(ValidadorPdfTest.PDF));
        assertThat(ficheiro.getHashSha256()).isEqualTo(esperado);
    }

    @Test
    void provaAceitaPdfPngEJpegPeloConteudo() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0};
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};

        assertThat(armazenamento.guardarProva(pdf, "atividades", dono).getTipoConteudo()).isEqualTo("application/pdf");
        Ficheiro p = armazenamento.guardarProva(new MockMultipartFile("anexos", "ecra.png", "image/png", png), "atividades", dono);
        assertThat(p.getTipoConteudo()).isEqualTo("image/png");
        assertThat(p.getCaminhoRelativo()).endsWith(".png");
        assertThat(armazenamento.guardarProva(new MockMultipartFile("anexos", "foto.jpg", "application/octet-stream", jpeg),
                "atividades", dono).getTipoConteudo()).isEqualTo("image/jpeg");
    }

    @Test
    void provaPdfDanificadoEhRecusada() {
        var cortado = new MockMultipartFile("anexos", "prova.pdf", "application/pdf", "%PDF-1.4\n1 0 obj<</Ty".getBytes());

        assertThatThrownBy(() -> armazenamento.guardarProva(cortado, "atividades", dono))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O PDF está danificado ou incompleto.");
    }

    @Test
    void provaRecusaOutroConteudoMesmoComNomeDeImagem() {
        var texto = new MockMultipartFile("anexos", "falso.png", "image/png", "ola mundo".getBytes());

        assertThatThrownBy(() -> armazenamento.guardarProva(texto, "atividades", dono))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O anexo deve ser PDF, PNG ou JPEG.");
    }

    @Test
    void pastaComPontoPontoEhRecusada() {
        assertThatThrownBy(() -> armazenamento.guardarPdf(pdf, "../fora", dono))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void apagarSemTransacaoRemoveODoDisco() throws Exception {
        Ficheiro ficheiro = armazenamento.guardarPdf(pdf, "cv", dono);
        Path gravado = raiz.resolve(ficheiro.getCaminhoRelativo());

        armazenamento.apagar(ficheiro);

        assertThat(Files.exists(gravado)).isFalse();
    }

    private static MockMultipartFile pdfDe(int bytes) {
        // Um PDF verdadeiro seguido de espaços até ao tamanho pedido.
        byte[] conteudo = new byte[bytes];
        java.util.Arrays.fill(conteudo, (byte) ' ');
        byte[] pdf = PdfDeTeste.VALIDO;
        System.arraycopy(pdf, 0, conteudo, 0, pdf.length);
        return new MockMultipartFile("ficheiro", "grande.pdf", "application/pdf", conteudo);
    }

    @Test
    void cvOuDocumentoAcimaDe5MbRecusado() {
        assertThatThrownBy(() -> armazenamento.guardarPdf(pdfDe(6 * 1024 * 1024), "cv", usuario(1, "a@x.ao")))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("O ficheiro excede o limite de 5 MB.");
    }

    @Test
    void relatorioAte10MbAceite() {
        Ficheiro f = armazenamento.guardarPdf(pdfDe(6 * 1024 * 1024), "relatorios", usuario(1, "a@x.ao"),
                ArmazenamentoFicheiros.LIMITE_RELATORIO_BYTES);
        assertThat(f.getTamanhoBytes()).isEqualTo(6L * 1024 * 1024);
    }

    @Test
    void guardarDocumentoDocxGravaComExtensaoETipo() throws Exception {
        var docx = new MockMultipartFile("ficheiro", "modelo.docx", ValidadorDocumentoTest.DOCX,
                ValidadorDocumentoTest.zip("word/document.xml"));
        Ficheiro f = armazenamento.guardarDocumento(docx, "apoio", dono);
        assertThat(f.getCaminhoRelativo()).startsWith("apoio/").endsWith(".docx");
        assertThat(f.getTipoConteudo()).isEqualTo(ValidadorDocumentoTest.DOCX);
    }

    @Test
    void guardarDocumentoAcimaDe10MbDa413() {
        byte[] grande = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(ValidadorPdfTest.PDF, 0, grande, 0, ValidadorPdfTest.PDF.length);
        var f = new MockMultipartFile("ficheiro", "grande.pdf", "application/pdf", grande);
        assertThatThrownBy(() -> armazenamento.guardarDocumento(f, "apoio", dono))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("10 MB");
    }
}
