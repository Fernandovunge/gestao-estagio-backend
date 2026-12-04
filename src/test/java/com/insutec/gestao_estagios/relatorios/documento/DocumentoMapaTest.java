package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioMapaService;

import com.insutec.gestao_estagios.relatorios.service.RelatorioMapaService.LinhaMapa;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentoMapaTest {

    private static final Ambito AMBITO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null);

    private static final List<LinhaMapa> LINHAS = List.of(
            new LinhaMapa(1, "N1", "Ana", "Engenharia Informática", "Em curso", "Kianda Tech", "Prof. Luís",
                    LocalDate.parse("2026-11-02"), LocalDate.parse("2027-01-29"), null),
            new LinhaMapa(2, "N2", "Bia", "Engenharia Informática", "Em busca", null, null, null, null, null),
            new LinhaMapa(3, "N3", "Gil", "Gestão de Empresas", "Concluído", "Unitel", null,
                    LocalDate.parse("2026-10-05"), LocalDate.parse("2026-11-30"), null));

    private static DocumentoMapa relatorio() {
        RelatorioMapaService dados = mock(RelatorioMapaService.class);
        when(dados.recolher(any())).thenReturn(LINHAS);
        return new DocumentoMapa(dados, new ConversorPdf(), new EscritorExcel());
    }

    @Test
    void paisagemETotais() {
        String html = relatorio().html(AMBITO);

        assertThat(html).contains("size: A4 landscape;").contains("RC-M-2026-12").contains("Mapa Geral de Estágios")
                .contains("1. Síntese").contains("2. Estudantes").contains("3. Totais por estado")
                .contains("O mapa abrange três estudantes do ano letivo 2026/2027: um com estágio em curso, um com estágio concluído e um ainda sem estágio.")
                .contains("2 nov. 2026").contains("—");
        String totais = html.substring(html.indexOf("3. Totais por estado"));
        for (String estado : RelatorioMapaService.ESTADOS) {
            assertThat(totais).contains("<td>" + (estado.equals("A aguardar aprovação") ? "A aguardar aprovação" : estado) + "</td>");
        }
        assertThat(totais.split("<tr>")).hasSize(1 + 1 + RelatorioMapaService.ESTADOS.size());
    }

    @Test
    void pdf() {
        byte[] pdf = relatorio().pdf(AMBITO);
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
    }

    @Test
    void excelEstudantesETotais() throws Exception {
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(relatorio().xlsx(AMBITO)))) {
            List<Sheet> folhas = wb.getSheets().toList();
            assertThat(folhas).extracting(Sheet::getName).containsExactly("Estudantes", "Totais");
            List<Row> totais = folhas.get(1).read();
            Row emCurso = totais.stream().filter(r -> "Em curso".equals(r.getCellText(0))).findFirst().orElseThrow();
            assertThat(emCurso.getCell(1).asNumber()).isEqualByComparingTo("1");
        }
    }
}
