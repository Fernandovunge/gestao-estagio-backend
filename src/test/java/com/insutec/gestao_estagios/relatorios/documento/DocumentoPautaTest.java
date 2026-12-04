package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioPautaService;

import com.insutec.gestao_estagios.relatorios.service.RelatorioPautaService.BlocoCurso;
import com.insutec.gestao_estagios.relatorios.service.RelatorioPautaService.LinhaPauta;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentoPautaTest {

    private static final Ambito AMBITO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null);

    private static LinhaPauta linha(String nome, String nota, String resultado, boolean alerta) {
        return new LinhaPauta("N1", nome, "Kianda Tech & Filhos", new BigDecimal("18.0"), new BigDecimal("14.1"),
                new BigDecimal("320.0"), nota == null ? null : new BigDecimal(nota), resultado, alerta);
    }

    private static DocumentoPauta relatorio(List<BlocoCurso> blocos) {
        RelatorioPautaService dados = mock(RelatorioPautaService.class);
        when(dados.recolher(any())).thenReturn(blocos);
        return new DocumentoPauta(dados, new ConversorPdf(), new EscritorExcel());
    }

    private static final List<BlocoCurso> BLOCOS = List.of(
            new BlocoCurso("Engenharia Informática", List.of(linha("Ana", "16.0", "Aprovado", false),
                    linha("Bruno", "8.0", "Reprovado", true), linha("Carla", null, "Por avaliar", false))),
            new BlocoCurso("Gestão de Empresas", List.of(linha("Gil", "13.0", "Aprovado", false))));

    private static String texto(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc).replaceAll("\\s+", " ");
        }
    }

    @Test
    void pdfComBlocoPorCurso() throws Exception {
        DocumentoPauta r = relatorio(BLOCOS);
        String html = r.html(AMBITO);
        String t = texto(r.pdf(AMBITO));

        // O PDF junta "fi" numa ligadura que o extrator de texto perde: a frase confere-se no HTML.
        assertThat(html).contains("#1d4ed8").contains("RC-P-2026-12")
                .contains("foram avaliados três estágios, dois dos quais aprovados (taxa de aprovação de 67 %), com média final de 12,3 valores");
        assertThat(t).contains("Pauta Consolidada por Curso")
                .contains("1. Síntese")
                .contains("2. Engenharia Informática").contains("3. Gestão de Empresas")
                .contains("Avaliados 2 · Aprovados 1 · Reprovados 1 · Média 12,0")
                .contains("Avaliados 1 · Aprovados 1 · Reprovados 0 · Média 13,0")
                .contains("18,0").contains("14,1").contains("320,0");
    }

    @Test
    void semEstagiosTerminados() throws Exception {
        String t = texto(relatorio(List.of()).pdf(AMBITO));
        assertThat(t).contains("No ano letivo 2026/2027 ainda não há estágios terminados.");
    }

    @Test
    void excelFolhaPorCurso() throws Exception {
        byte[] xlsx = relatorio(BLOCOS).xlsx(AMBITO);
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(wb.getSheets().map(Sheet::getName).toList()).containsExactly("Engenharia Informática", "Gestão de Empresas");
        }
    }
}
