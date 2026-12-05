package com.insutec.gestao_estagios.relatorios.documento;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ModeloDocumentoTest {

    private final ConversorPdf conversor = new ConversorPdf();

    private static ModeloDocumento modelo() {
        return new ModeloDocumento(Cores.EMPRESA, "Sistema de Gestão de Estágios", "RS-0001-2026-48",
                "Relatório de Acompanhamento de Estágios",
                List.of(new String[]{"Entidade acolhedora", "Kianda Tech, Lda."}, new String[]{"Período", "23 a 29 nov. 2026"},
                        new String[]{"Destinatário", "Responsável pelos estágios"}, new String[]{"Emitido em", "30 nov. 2026, 07:00"}),
                "Documento emitido automaticamente pelo Sistema de Gestão de Estágios do INSUTEC.");
    }

    private static Tabela tabela(int linhas, String primeira) {
        List<List<Tabela.Celula>> l = new ArrayList<>();
        for (int i = 0; i < linhas; i++) {
            l.add(List.of(Tabela.Celula.de(i == 0 ? primeira : "Estagiário " + i), Tabela.Celula.de(String.valueOf(i))));
        }
        return new Tabela(List.of(new Tabela.Coluna("Estagiário", false), new Tabela.Coluna("Horas", true)), l);
    }

    private static String texto(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    @Test
    void escapaTextoEAceitaAcentos() throws Exception {
        String nome = "Kianda & Filhos <Lda> \"Sul\" — Ação";
        ModeloDocumento m = modelo().tabela("1. Estágios", tabela(1, nome), null);

        assertThat(m.html()).contains("Kianda &amp; Filhos &lt;Lda&gt; &quot;Sul&quot;");
        assertThat(texto(conversor.converter(m.html()))).contains(nome);
    }

    @Test
    void paisagem() {
        assertThat(modelo().html()).contains("size: A4;").doesNotContain("landscape");
        assertThat(modelo().paisagem().html()).contains("size: A4 landscape;");
    }

    @Test
    void secaoVaziaNaoAparece() {
        ModeloDocumento m = modelo().paragrafo("1. Síntese do período", "Texto.").tabela("3. X", tabela(0, ""), null);
        assertThat(m.html()).contains("1. Síntese do período").doesNotContain("3. X");
    }

    @Test
    void tabelaLongaContinuaNaPaginaSeguinte() throws Exception {
        byte[] pdf = conversor.converter(modelo().tabela("1. Estágios", tabela(60, "Primeiro"), "Nota final.").html());
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            int paginas = doc.getNumberOfPages();
            assertThat(paginas).isGreaterThanOrEqualTo(2);
            for (int p = 1; p <= paginas; p++) {
                PDFTextStripper s = new PDFTextStripper();
                s.setStartPage(p);
                s.setEndPage(p);
                String t = s.getText(doc);
                assertThat(t).contains("Estagiário").contains("Página " + p + " de " + paginas);
            }
        }
    }

    @Test
    void destaqueSaiAVermelho() {
        Tabela t = new Tabela(List.of(new Tabela.Coluna("Prioridade", false)), List.of(List.of(Tabela.Celula.alerta("Alta"))));
        String html = modelo().tabela("2. Pendentes", t, null).html();
        assertThat(html).contains("class=\"alerta\">Alta").containsPattern("\\.alerta\\s*\\{[^}]*color:\\s*#a3401f");
    }

    @Test
    void usaACorDoPapel() {
        String html = new ModeloDocumento(Cores.COORDENACAO, "Coordenação de Estágios", "RC", "T", List.of(), "R")
                .tabela("1. X", tabela(1, "a"), null).html();
        assertThat(html).contains("#1d4ed8").doesNotContain("#173f46");
    }

    @Test
    void textoSemTituloETabelaSemTitulo() {
        String html = modelo().texto("Declara-se <isto>.").tabela(null, tabela(1, "a"), null).html();
        assertThat(html).contains("<p class=\"texto\">Declara-se &lt;isto&gt;.</p><table>");
    }

    @Test
    void assinatura() throws Exception {
        ModeloDocumento m = modelo().assinatura("Luanda, 4 de dezembro de 2026.", "A Coordenação de Estágios");
        assertThat(m.html()).contains("<p class=\"local\">Luanda, 4 de dezembro de 2026.</p>")
                .contains("<div class=\"assinatura\"><div class=\"linha\"></div><div>A Coordenação de Estágios</div></div>")
                .containsPattern("\\.assinatura\\s*\\{");
        assertThat(texto(conversor.converter(m.html()))).contains("A Coordenação de Estágios");
    }

    @Test
    void tituloSubtituloELargurasFixas() {
        String html = modelo().titulo("3. Estagiários por área").subtitulo("Informática — 2 estagiários")
                .tabela(null, tabela(1, "a"), null, 60, 40).html();
        assertThat(html).contains("<h2>3. Estagiários por área</h2><h3>Informática — 2 estagiários</h3>")
                .contains("<table class=\"fixa\"><colgroup><col style=\"width:60%\"/><col style=\"width:40%\"/></colgroup><thead>");
    }
}
