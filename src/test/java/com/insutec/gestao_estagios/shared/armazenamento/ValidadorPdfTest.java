package com.insutec.gestao_estagios.shared.armazenamento;

import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.apoio.PdfDeTeste;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidadorPdfTest {

    static final byte[] PDF = PdfDeTeste.VALIDO;

    private static MockMultipartFile ficheiro(String nome, String tipo, byte[] conteudo) {
        return new MockMultipartFile("ficheiro", nome, tipo, conteudo);
    }

    @Test
    void aceitaPdfVerdadeiro() {
        assertThatCode(() -> ValidadorPdf.validar(ficheiro("cv.pdf", "application/pdf", PDF)))
                .doesNotThrowAnyException();
    }

    @Test
    void rejeitaFicheiroVazio() {
        assertThatThrownBy(() -> ValidadorPdf.validar(ficheiro("cv.pdf", "application/pdf", new byte[0])))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O ficheiro está vazio.");
    }

    @Test
    void rejeitaConteudoQueNaoEhPdfMesmoComNomeETipoDePdf() {
        byte[] gif = "GIF89a....".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> ValidadorPdf.validar(ficheiro("cv.pdf", "application/pdf", gif)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só são aceites ficheiros PDF.");
    }

    @Test
    void rejeitaPdfEnviadoComOutroTipo() {
        assertThatThrownBy(() -> ValidadorPdf.validar(ficheiro("cv.png", "image/png", PDF)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só são aceites ficheiros PDF.");
    }

    @Test
    void rejeitaPdfDanificado() {
        byte[] cortado = "%PDF-1.4\n1 0 obj<</Type/Catalog/Pa".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> ValidadorPdf.validar(ficheiro("cv.pdf", "application/pdf", cortado)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O PDF está danificado ou incompleto.");
    }

    @Test
    void rejeitaPdfComSenha() throws Exception {
        assertThatThrownBy(() -> ValidadorPdf.validar(ficheiro("cv.pdf", "application/pdf", comSenha())))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O PDF está protegido por senha; envie uma versão sem senha.");
    }

    @Test
    void aceitaPdfGeradoPorUmaFerramenta() throws Exception {
        try (var doc = new org.apache.pdfbox.pdmodel.PDDocument(); var saida = new java.io.ByteArrayOutputStream()) {
            doc.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            doc.save(saida);
            assertThatCode(() -> ValidadorPdf.validar(ficheiro("cv.pdf", "application/pdf", saida.toByteArray())))
                    .doesNotThrowAnyException();
        }
    }

    private static byte[] comSenha() throws Exception {
        try (var doc = new org.apache.pdfbox.pdmodel.PDDocument(); var saida = new java.io.ByteArrayOutputStream()) {
            doc.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            var protecao = new org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy(
                    "dono", "abrir", new org.apache.pdfbox.pdmodel.encryption.AccessPermission());
            protecao.setEncryptionKeyLength(128);
            doc.protect(protecao);
            doc.save(saida);
            return saida.toByteArray();
        }
    }
}
