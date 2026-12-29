package com.insutec.gestao_estagios.relatorios.documento;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * A moldura comum dos relatórios (spec 2026-12-04, secção 3): cabeçalho da instituição (logótipo e nome), título, identificação,
 * secções numeradas e rodapé com "Página X de Y". Gera XHTML para o {@link ConversorPdf}; todo o texto é escapado.
 */
public final class ModeloDocumento {

    /** O lugar do logótipo da instituição no cabeçalho; o {@link ConversorPdf} troca-o pela imagem (ou por nada). */
    public static final String LUGAR_LOGOTIPO = "<!--logotipo-->";
    /** O lugar do nome da instituição ("nome — sigla") no cabeçalho. */
    public static final String LUGAR_NOME = "<!--nome-instituicao-->";
    /** O lugar dos contactos no rodapé de cada página (texto do CSS); o conversor junta " · contactos" ou nada. */
    public static final String LUGAR_CONTACTOS_RODAPE = "@@contactos@@";
    /** O lugar dos contactos dentro do HTML (a carta); o conversor põe um {@code <div class="contactos">} ou nada. */
    public static final String LUGAR_CONTACTOS = "<!--contactos-->";

    private static final String CSS = lerCss();

    private final Cores cores;
    private final String rodape;
    private final StringBuilder corpo = new StringBuilder();
    private boolean paisagem;

    public ModeloDocumento(Cores cores, String area, String referencia, String titulo, List<String[]> identificacao, String rodape) {
        this.cores = cores;
        this.rodape = rodape;
        corpo.append("<table class=\"topo\"><tr><td>").append(LUGAR_LOGOTIPO).append("<div class=\"instituicao\">").append(LUGAR_NOME).append("</div>")
                .append("<div class=\"area\">").append(e(area)).append("</div></td>")
                .append("<td class=\"ref\">Ref.ª ").append(e(referencia)).append("</td></tr></table>")
                .append("<h1>").append(e(titulo)).append("</h1>");
        if (!identificacao.isEmpty()) {
            corpo.append("<table class=\"identificacao\">");
            for (int i = 0; i < identificacao.size(); i += 2) {
                corpo.append("<tr>");
                par(identificacao.get(i));
                if (i + 1 < identificacao.size()) {
                    par(identificacao.get(i + 1));
                } else {
                    corpo.append("<td></td><td></td>");
                }
                corpo.append("</tr>");
            }
            corpo.append("</table>");
        }
    }

    private void par(String[] par) {
        corpo.append("<td class=\"rotulo\">").append(e(par[0])).append("</td><td>").append(e(par[1])).append("</td>");
    }

    /** A4 deitado, para tabelas largas (Mapa Geral de Estágios). */
    public ModeloDocumento paisagem() {
        this.paisagem = true;
        return this;
    }

    public ModeloDocumento paragrafo(String numeroETitulo, String texto) {
        corpo.append("<h2>").append(e(numeroETitulo)).append("</h2><p>").append(e(texto)).append("</p>");
        return this;
    }

    /** Texto corrido sem título (declarações). */
    public ModeloDocumento texto(String texto) {
        corpo.append("<p class=\"texto\">").append(e(texto)).append("</p>");
        return this;
    }

    /** O local e a data, e o espaço para a assinatura de quem emite (declarações). */
    public ModeloDocumento assinatura(String localEData, String cargo) {
        corpo.append("<p class=\"local\">").append(e(localEData)).append("</p><div class=\"assinatura\"><div class=\"linha\"></div><div>")
                .append(e(cargo)).append("</div></div>");
        return this;
    }

    /**
     * Como {@link #tabela(String, Tabela, String)}, com a largura de cada coluna (em %), para várias tabelas seguidas
     * ficarem alinhadas.
     */
    public ModeloDocumento tabela(String numeroETitulo, Tabela t, String notaFinal, int... larguras) {
        int antes = corpo.length();
        tabela(numeroETitulo, t, notaFinal);
        int i = corpo.indexOf("<table>", antes);
        if (i >= 0 && larguras.length > 0) {
            StringBuilder cols = new StringBuilder("<table class=\"fixa\"><colgroup>");
            for (int l : larguras) {
                cols.append("<col style=\"width:").append(l).append("%\"/>");
            }
            corpo.replace(i, i + "<table>".length(), cols.append("</colgroup>").toString());
        }
        return this;
    }

    /** Não acrescenta nada quando a tabela não tem linhas: as secções vazias não aparecem. Sem título, só a tabela. */
    public ModeloDocumento tabela(String numeroETitulo, Tabela t, String notaFinal) {
        if (t.linhas().isEmpty()) {
            return this;
        }
        if (numeroETitulo != null) {
            corpo.append("<h2>").append(e(numeroETitulo)).append("</h2>");
        }
        corpo.append("<table><thead><tr>");
        for (Tabela.Coluna c : t.colunas()) {
            corpo.append(c.numerica() ? "<th class=\"n\">" : "<th>").append(e(c.titulo())).append("</th>");
        }
        corpo.append("</tr></thead><tbody>");
        for (List<Tabela.Celula> linha : t.linhas()) {
            corpo.append("<tr>");
            for (int i = 0; i < linha.size(); i++) {
                Tabela.Celula c = linha.get(i);
                boolean numerica = i < t.colunas().size() && t.colunas().get(i).numerica();
                String classe = (numerica ? "n" : "") + (c.destaque() ? (numerica ? " alerta" : "alerta") : "");
                corpo.append(classe.isEmpty() ? "<td>" : "<td class=\"" + classe + "\">").append(e(c.texto())).append("</td>");
            }
            corpo.append("</tr>");
        }
        corpo.append("</tbody></table>");
        if (notaFinal != null && !notaFinal.isBlank()) {
            corpo.append("<div class=\"nota\">").append(e(notaFinal)).append("</div>");
        }
        return this;
    }

    public String html() {
        String css = CSS.replace("{{TAMANHO}}", paisagem ? "A4 landscape" : "A4").replace("{{PAPEL}}", cores.papel()).replace("{{TITULO}}", cores.titulo())
                .replace("{{RODAPE}}", textoCss(rodape) + LUGAR_CONTACTOS_RODAPE);
        return "<!DOCTYPE html><html lang=\"pt\"><head><meta charset=\"UTF-8\"/><style>" + css + "</style></head><body>"
                + corpo + "</body></html>";
    }

    /** Texto para dentro de uma cadeia do CSS ("..."). */
    static String textoCss(String texto) {
        return texto.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    static String e(String texto) {
        if (texto == null) {
            return "";
        }
        StringBuilder s = new StringBuilder(texto.length());
        for (char c : texto.toCharArray()) {
            switch (c) {
                case '&' -> s.append("&amp;");
                case '<' -> s.append("&lt;");
                case '>' -> s.append("&gt;");
                case '"' -> s.append("&quot;");
                case '\'' -> s.append("&#39;");
                default -> s.append(c);
            }
        }
        return s.toString();
    }

    private static String lerCss() {
        try (InputStream in = ModeloDocumento.class.getResourceAsStream("/relatorios/documento.css")) {
            if (in == null) {
                throw new IOException("documento.css em falta");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
