package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioHorasService;

import com.insutec.gestao_estagios.relatorios.service.RelatorioHorasService.LinhaHoras;
import org.apache.pdfbox.Loader;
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

class DocumentoHorasTest {

    private static final Ambito AMBITO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null);

    private static final List<LinhaHoras> LINHAS = List.of(
            new LinhaHoras("N1", "Ana Costa", "Engenharia Informática", "Kianda Tech", "Concluído", new BigDecimal("80"),
                    new BigDecimal("70"), 88, 92.0),
            new LinhaHoras("N2", "Bruno Lopes", "Engenharia Informática", "Kianda Tech", "Em curso", new BigDecimal("120"),
                    new BigDecimal("40.5"), 34, 80.0),
            new LinhaHoras("N3", "Carla Dias", "Gestão", "Externa, Lda.", "Concluído", new BigDecimal("80"),
                    new BigDecimal("96"), 120, null));

    private static DocumentoHoras relatorio(List<LinhaHoras> l) {
        RelatorioHorasService dados = mock(RelatorioHorasService.class);
        when(dados.recolher(any())).thenReturn(l);
        return new DocumentoHoras(dados, new ConversorPdf(), new EscritorExcel());
    }

    @Test
    void html() {
        String html = relatorio(LINHAS).html(AMBITO);
        assertThat(html).contains("RC-H-2026-12").contains("Assiduidade e Cumprimento de Horas").contains("A4 landscape")
                .contains("1. Síntese").contains("2. Por estudante")
                .contains("<th class=\"n\">Horas exigidas</th>").contains("<th class=\"n\">Assiduidade</th>")
                .contains("<td class=\"n alerta\">88 %</td>").contains("<td class=\"n alerta\">80 %</td>")
                .contains("<td class=\"n\">40,5</td>").contains("<td class=\"n\">—</td>")
                .contains("Dos três estágios, dois já terminaram; um deles terminou sem as horas exigidas.")
                .contains("Um estágio tem a assiduidade abaixo de 85 %.");
    }

    @Test
    void semEstagios() {
        assertThat(relatorio(List.of()).html(AMBITO)).contains("No ano letivo 2026/2027 ainda não há estágios a decorrer ou terminados.");
    }

    @Test
    void pdfEExcel() throws Exception {
        DocumentoHoras r = relatorio(LINHAS);
        try (var pdf = Loader.loadPDF(r.pdf(AMBITO))) {
            assertThat(pdf.getPage(0).getMediaBox().getWidth()).isGreaterThan(pdf.getPage(0).getMediaBox().getHeight());
        }
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(r.xlsx(AMBITO)))) {
            assertThat(wb.getSheets().map(Sheet::getName).toList()).containsExactly("Por estudante");
        }
    }

    @Test
    void interrompidoNaoFicaAVermelhoNaAssiduidade() {
        com.insutec.gestao_estagios.relatorios.service.RelatorioHorasService.LinhaHoras interrompido =
                new com.insutec.gestao_estagios.relatorios.service.RelatorioHorasService.LinhaHoras("1", "Ana", "EI", "Kianda", "Interrompido",
                        new java.math.BigDecimal("80"), java.math.BigDecimal.ZERO, 0, 0.0);
        assertThat(interrompido.alertaAssiduidade()).isFalse();
        com.insutec.gestao_estagios.relatorios.service.RelatorioHorasService.LinhaHoras emCurso =
                new com.insutec.gestao_estagios.relatorios.service.RelatorioHorasService.LinhaHoras("1", "Ana", "EI", "Kianda", "Em curso",
                        new java.math.BigDecimal("80"), java.math.BigDecimal.ZERO, 0, 60.0);
        assertThat(emCurso.alertaAssiduidade()).isTrue();
    }
}
