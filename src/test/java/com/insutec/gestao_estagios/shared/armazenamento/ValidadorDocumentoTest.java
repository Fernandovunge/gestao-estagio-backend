package com.insutec.gestao_estagios.shared.armazenamento;

import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidadorDocumentoTest {

    static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    static final String MENSAGEM = "Só são aceites ficheiros PDF ou Word (.docx).";

    /** ZIP com as entradas indicadas (um .docx verdadeiro tem word/document.xml). */
    static byte[] zip(String... entradas) throws IOException {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(saida)) {
            for (String e : entradas) {
                z.putNextEntry(new ZipEntry(e));
                z.write("<x/>".getBytes());
                z.closeEntry();
            }
        }
        return saida.toByteArray();
    }

    @Test
    void aceitaPdf() {
        var f = new MockMultipartFile("ficheiro", "regulamento.pdf", "application/pdf", ValidadorPdfTest.PDF);
        assertThat(ValidadorDocumento.tipo(f)).isEqualTo("application/pdf");
    }

    @Test
    void aceitaDocx() throws IOException {
        var f = new MockMultipartFile("ficheiro", "modelo.docx", DOCX, zip("[Content_Types].xml", "word/document.xml"));
        assertThat(ValidadorDocumento.tipo(f)).isEqualTo(DOCX);
    }

    @Test
    void aceitaDocxEPdfEnviadosComoOctetStream() throws IOException {
        var docx = new MockMultipartFile("ficheiro", "modelo.docx", "application/octet-stream", zip("[Content_Types].xml", "word/document.xml"));
        assertThat(ValidadorDocumento.tipo(docx)).isEqualTo(DOCX);
        var pdf = new MockMultipartFile("ficheiro", "regulamento.pdf", "application/octet-stream", ValidadorPdfTest.PDF);
        assertThat(ValidadorDocumento.tipo(pdf)).isEqualTo("application/pdf");
        var lixo = new MockMultipartFile("ficheiro", "x.bin", "application/octet-stream", "nada".getBytes());
        assertThatThrownBy(() -> ValidadorDocumento.tipo(lixo)).hasMessage(MENSAGEM);
    }

    @Test
    void recusaZipSemWordDocument() throws IOException {
        var f = new MockMultipartFile("ficheiro", "falso.docx", DOCX, zip("xl/workbook.xml"));
        assertThatThrownBy(() -> ValidadorDocumento.tipo(f)).isInstanceOf(RegraNegocioException.class).hasMessage(MENSAGEM);
    }

    @Test
    void recusaPdfComTipoWord() {
        var f = new MockMultipartFile("ficheiro", "falso.docx", DOCX, ValidadorPdfTest.PDF);
        assertThatThrownBy(() -> ValidadorDocumento.tipo(f)).isInstanceOf(RegraNegocioException.class).hasMessage(MENSAGEM);
    }

    @Test
    void recusaDoc() {
        var f = new MockMultipartFile("ficheiro", "antigo.doc", "application/msword", new byte[] {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0});
        assertThatThrownBy(() -> ValidadorDocumento.tipo(f)).isInstanceOf(RegraNegocioException.class).hasMessage(MENSAGEM);
    }

    @Test
    void recusaVazio() {
        var f = new MockMultipartFile("ficheiro", "v.pdf", "application/pdf", new byte[0]);
        assertThatThrownBy(() -> ValidadorDocumento.tipo(f)).isInstanceOf(RegraNegocioException.class).hasMessage("O ficheiro está vazio.");
    }

    @Test
    void pdfComTipoGenericoTambemEhAbertoEValidado() {
        var cortado = new org.springframework.mock.web.MockMultipartFile("ficheiro", "doc.pdf", "application/octet-stream",
                "%PDF-1.4\n1 0 obj<</Ty".getBytes());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ValidadorDocumento.tipo(cortado))
                .isInstanceOf(com.insutec.gestao_estagios.shared.exception.RegraNegocioException.class)
                .hasMessage("O PDF está danificado ou incompleto.");
    }
}
