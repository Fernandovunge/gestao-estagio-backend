package com.insutec.gestao_estagios.relatorios.documento;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConversorPdfTest {

    private final ConversorPdf conversor = new ConversorPdf();

    @Test
    void converteComAcentosELetrasEmbutidas() throws Exception {
        byte[] pdf = conversor.converter("<html><body style=\"font-family:'Public Sans'\">"
                + "<h1 style=\"font-family:'Source Serif 4'\">Relatório — Ação</h1><p>Texto corrido</p></body></html>");

        assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("Relatório — Ação");
            PDResources recursos = doc.getPage(0).getResources();
            List<String> letras = new ArrayList<>();
            for (COSName nome : recursos.getFontNames()) {
                letras.add(recursos.getFont(nome).getName());
            }
            assertThat(letras).anyMatch(n -> n.replace(" ", "").contains("PublicSans"));
            assertThat(letras).anyMatch(n -> n.replace(" ", "").contains("SourceSerif4"));
        }
    }

    @Test
    void htmlMalFormadoDaErroClaro() {
        // Os modelos geram XHTML: um documento mal formado é um erro de programação, não um PDF estragado.
        assertThatThrownBy(() -> conversor.converter("<html><body><p>sem fecho"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Não foi possível gerar o PDF.");
    }

    @Test
    void naoAvisaQueFaltaALetraSymbol() {
        new ConversorPdf();
        org.springframework.boot.logging.LoggingSystem sistema =
                org.springframework.boot.logging.LoggingSystem.get(ConversorPdf.class.getClassLoader());
        assertThat(sistema.getLoggerConfiguration("org.apache.pdfbox.pdmodel.font.PDType1Font").getEffectiveLevel())
                .isEqualTo(org.springframework.boot.logging.LogLevel.ERROR);
    }
}
