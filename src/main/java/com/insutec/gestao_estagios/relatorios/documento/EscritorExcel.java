package com.insutec.gestao_estagios.relatorios.documento;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Escreve as tabelas dos relatórios em .xlsx: uma folha por tabela, com o título e a identificação no topo. */
@Component
public class EscritorExcel {

    /** Nome da folha (cortado a 31 caracteres, sem []:*?/\), título, identificação e a tabela. */
    public record Folha(String nome, String titulo, List<String[]> identificacao, Tabela tabela) {
    }

    private static final Pattern NUMERO = Pattern.compile("^-?\\d+(?:[.,]\\d+)?$");
    private static final Pattern PERCENTAGEM = Pattern.compile("^(-?\\d+(?:[.,]\\d+)?)\\s*%$");

    public byte[] escrever(List<Folha> folhas) {
        return escrever(folhas, Cores.EMPRESA);
    }

    /** Com o cabeçalho das tabelas na cor do papel (azul para a coordenação). */
    public byte[] escrever(List<Folha> folhas, Cores cores) {
        String cor = cores.papel().replace("#", "").toUpperCase();
        try (ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            Workbook livro = new Workbook(saida, "Gestao de Estagios INSUTEC", "1.0");
            Set<String> usados = new HashSet<>();
            for (Folha f : folhas) {
                escreverFolha(livro.newWorksheet(nomeUnico(f.nome(), usados)), f, cor);
            }
            livro.finish();
            return saida.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static void escreverFolha(Worksheet ws, Folha f, String cor) {
        int linha = 0;
        ws.value(linha, 0, f.titulo());
        ws.style(linha, 0).bold().fontSize(13).set();
        linha++;
        for (String[] par : f.identificacao()) {
            ws.value(linha, 0, par[0]);
            ws.value(linha, 1, par[1]);
            ws.style(linha, 0).fontColor("5B6B6E").set();
            linha++;
        }
        linha++;
        List<Tabela.Coluna> colunas = f.tabela().colunas();
        for (int c = 0; c < colunas.size(); c++) {
            ws.value(linha, c, colunas.get(c).titulo());
            ws.style(linha, c).bold().fontColor("FFFFFF").fillColor(cor).set();
            ws.width(c, Math.max(12, Math.min(48, colunas.get(c).titulo().length() + 4)));
        }
        linha++;
        for (List<Tabela.Celula> l : f.tabela().linhas()) {
            for (int c = 0; c < l.size(); c++) {
                String texto = l.get(c).texto();
                boolean numerica = c < colunas.size() && colunas.get(c).numerica();
                escreverCelula(ws, linha, c, texto, numerica);
                if (l.get(c).destaque()) {
                    ws.style(linha, c).bold().fontColor("A3401F").set();
                }
            }
            linha++;
        }
    }

    private static void escreverCelula(Worksheet ws, int linha, int coluna, String texto, boolean numerica) {
        String t = texto == null ? "" : texto.trim();
        if (numerica) {
            Matcher pct = PERCENTAGEM.matcher(t);
            if (pct.matches()) {
                ws.value(linha, coluna, new BigDecimal(pct.group(1).replace(',', '.')).movePointLeft(2));
                ws.style(linha, coluna).format("0%").set();
                return;
            }
            if (NUMERO.matcher(t).matches()) {
                ws.value(linha, coluna, new BigDecimal(t.replace(',', '.')));
                return;
            }
        }
        ws.value(linha, coluna, texto);
    }

    static String nomeUnico(String nome, Set<String> usados) {
        String base = nome.replaceAll("[\\[\\]:*?/\\\\]", " ").replaceAll("\\s+", " ").trim();
        if (base.isEmpty()) {
            base = "Folha";
        }
        base = base.length() > 31 ? base.substring(0, 31).trim() : base;
        String candidato = base;
        for (int i = 2; !usados.add(candidato.toLowerCase()); i++) {
            String sufixo = " (" + i + ")";
            candidato = (base.length() + sufixo.length() > 31 ? base.substring(0, 31 - sufixo.length()) : base) + sufixo;
        }
        return candidato;
    }
}
