package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService;

import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService.Evolucao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService.LinhaCurso;
import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService.Taxa;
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

class DocumentoTaxaTest {

    private static final Ambito AMBITO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null);

    private static LinhaCurso l(String curso, int av, int ap, int des, String media) {
        return new LinhaCurso(curso, av, ap, av - ap, des, media == null ? null : new BigDecimal(media));
    }

    private static final Taxa TAXA = new Taxa(
            List.of(l("Engenharia Informática", 2, 1, 1, "12.0"), l("Gestão de Empresas", 1, 1, 0, "13.0")),
            List.of("2025/2026", "2026/2027"),
            List.of(new Evolucao("Engenharia Informática", List.of(l("Engenharia Informática", 2, 1, 0, "12.0"), l("Engenharia Informática", 2, 1, 1, "12.0"))),
                    new Evolucao("Gestão de Empresas", List.of(l("Gestão de Empresas", 0, 0, 0, null), l("Gestão de Empresas", 1, 1, 0, "13.0")))));

    private static DocumentoTaxa relatorio(Taxa t) {
        RelatorioTaxaService dados = mock(RelatorioTaxaService.class);
        when(dados.recolher(any())).thenReturn(t);
        return new DocumentoTaxa(dados, new ConversorPdf(), new EscritorExcel());
    }

    @Test
    void html() {
        String html = relatorio(TAXA).html(AMBITO);
        assertThat(html).contains("RC-T-2026-12").contains("Taxa de Aprovação e Aproveitamento")
                .contains("1. Síntese").contains("2. Por curso").contains("3. Evolução da taxa de aprovação").contains("4. Evolução da média final")
                .contains("foram avaliados três estágios, dois dos quais aprovados (taxa de aprovação de 67 %), com média final de 12,3 valores")
                .contains("No ano letivo anterior (2025/2026), a taxa de aprovação foi de 50 %.")
                .contains("<td>Total</td>").contains("<th class=\"n\">2025/2026</th>");
        String evolucao = html.substring(html.indexOf("3. Evolução"));
        assertThat(evolucao).contains("<td class=\"n\">—</td>").contains("<td class=\"n\">100 %</td>");
    }

    @Test
    void semAvaliados() {
        Taxa vazia = new Taxa(List.of(), List.of("2026/2027"), List.of());
        assertThat(relatorio(vazia).html(AMBITO)).contains("No ano letivo 2026/2027 ainda não há estágios avaliados.");
    }

    @Test
    void pdfEExcel() throws Exception {
        assertThat(new String(relatorio(TAXA).pdf(AMBITO), 0, 4)).isEqualTo("%PDF");
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(relatorio(TAXA).xlsx(AMBITO)))) {
            assertThat(wb.getSheets().map(Sheet::getName).toList()).containsExactly("Por curso", "Evolução da taxa", "Evolução da média");
        }
    }
}
