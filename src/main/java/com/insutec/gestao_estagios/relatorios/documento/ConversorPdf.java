package com.insutec.gestao_estagios.relatorios.documento;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.springframework.boot.logging.LogLevel;
import com.insutec.gestao_estagios.shared.armazenamento.TipoImagem;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * Converte o XHTML dos relatórios em PDF (spec 2026-12-04, secção 6), com as letras da aplicação embutidas:
 * Public Sans no texto e Source Serif 4 nos títulos.
 */
@Component
public class ConversorPdf {

    private static final String PASTA = "/relatorios/fontes/";

    /**
     * O openhtmltopdf carrega sempre as 14 letras padrão do PDF, também a Symbol, que nunca usamos; sem uma Symbol no
     * sistema, o PDFBox avisa que a troca por outra. O aviso não tem consequência, por isso fica só para erros.
     */
    private static final String AVISO_SYMBOL = "org.apache.pdfbox.pdmodel.font.PDType1Font";

    private final FonteIdentidade identidade;

    /** Sem logótipo (testes e documentos fora do sistema). */
    public ConversorPdf() {
        this(() -> FonteIdentidade.DadosIdentidade.PADRAO);
    }

    @Autowired
    public ConversorPdf(FonteIdentidade identidade) {
        this.identidade = identidade;
        LoggingSystem.get(ConversorPdf.class.getClassLoader()).setLogLevel(AVISO_SYMBOL, LogLevel.ERROR);
    }

    /**
     * Põe o logótipo, o nome e os contactos da instituição nos lugares que o modelo marcou (cabeçalho e rodapé dos
     * relatórios, rodapé da carta); sem logótipo ou sem contactos, o lugar fica vazio.
     */
    String comIdentidade(String html) {
        boolean temLugar = html.contains(ModeloDocumento.LUGAR_LOGOTIPO) || html.contains(ModeloDocumento.LUGAR_NOME)
                || html.contains(ModeloDocumento.LUGAR_CONTACTOS_RODAPE) || html.contains(ModeloDocumento.LUGAR_CONTACTOS);
        if (!temLugar) {
            return html;
        }
        FonteIdentidade.DadosIdentidade d = identidade.atual();
        String contactos = d.contactos() == null ? "" : d.contactos();
        String img = d.logotipo() == null ? "" : "<img class=\"logotipo\" src=\"" + TipoImagem.dataUri(d.logotipo()) + "\"/>";
        return html.replace(ModeloDocumento.LUGAR_LOGOTIPO, img)
                .replace(ModeloDocumento.LUGAR_NOME, ModeloDocumento.e(d.nomeCompleto()))
                .replace(ModeloDocumento.LUGAR_CONTACTOS_RODAPE, contactos.isEmpty() ? "" : " · " + ModeloDocumento.textoCss(contactos))
                .replace(ModeloDocumento.LUGAR_CONTACTOS, contactos.isEmpty() ? "" : "<div class=\"contactos\">" + ModeloDocumento.e(contactos) + "</div>");
    }

    public byte[] converter(String html) {
        html = comIdentidade(html);
        try (ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            PdfRendererBuilder construtor = new PdfRendererBuilder();
            construtor.useFastMode();
            letra(construtor, "PublicSans-Regular.ttf", "Public Sans", 400);
            letra(construtor, "PublicSans-SemiBold.ttf", "Public Sans", 600);
            letra(construtor, "SourceSerif4-Regular.ttf", "Source Serif 4", 400);
            letra(construtor, "SourceSerif4-SemiBold.ttf", "Source Serif 4", 600);
            construtor.withHtmlContent(html, null);
            construtor.toStream(saida);
            construtor.run();
            return saida.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Não foi possível gerar o PDF.", ex);
        }
    }

    private static void letra(PdfRendererBuilder construtor, String ficheiro, String familia, int peso) {
        construtor.useFont(() -> abrir(ficheiro), familia, peso, BaseRendererBuilder.FontStyle.NORMAL, true);
    }

    private static InputStream abrir(String ficheiro) {
        InputStream in = ConversorPdf.class.getResourceAsStream(PASTA + ficheiro);
        if (in == null) {
            throw new UncheckedIOException(new IOException("Letra em falta: " + ficheiro));
        }
        return in;
    }
}
