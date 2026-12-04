package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEntidadesService;

import com.insutec.gestao_estagios.relatorios.service.RelatorioEntidadesService.LinhaEntidade;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentoEntidadesTest {

    private static final Ambito AMBITO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null);

    private static final List<LinhaEntidade> LINHAS = List.of(
            new LinhaEntidade("Banco Sol", "Banca", 2, 3, 4, 2, 1),
            new LinhaEntidade("Externa, Lda.", null, null, null, 1, 0, 1),
            new LinhaEntidade("Kianda Tech", "Tecnologia", 1, 2, 0, 0, 0));

    private static DocumentoEntidades relatorio(List<LinhaEntidade> l) {
        RelatorioEntidadesService dados = mock(RelatorioEntidadesService.class);
        when(dados.recolher(any())).thenReturn(l);
        return new DocumentoEntidades(dados, new ConversorPdf(), new EscritorExcel());
    }

    @Test
    void html() {
        String html = relatorio(LINHAS).html(AMBITO);
        assertThat(html).contains("RC-N-2026-12").contains("Entidades Acolhedoras").contains("1. Síntese").contains("2. Por entidade")
                .contains("No ano letivo 2026/2027, 3 entidades publicaram vagas ou acolheram estagiários: 3 vagas publicadas, com 5 lugares, e 5 estágios, 2 dos quais concluídos.")
                .contains("<th class=\"n\">Lugares oferecidos</th>")
                .contains("<td>Externa, Lda.</td><td>—</td><td class=\"n\">—</td><td class=\"n\">—</td>")
                .contains("<td>Total</td><td></td><td class=\"n\">3</td><td class=\"n\">5</td><td class=\"n\">5</td><td class=\"n\">2</td><td class=\"n\">2</td>");
    }

    @Test
    void vazio() {
        assertThat(relatorio(List.of()).html(AMBITO))
                .contains("No ano letivo 2026/2027 ainda não há entidades com vagas publicadas ou estágios.");
    }

    @Test
    void excel() throws Exception {
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(relatorio(LINHAS).xlsx(AMBITO)))) {
            assertThat(wb.getSheets().map(Sheet::getName).toList()).containsExactly("Por entidade");
        }
        assertThat(relatorio(LINHAS).pdf(AMBITO)).isNotEmpty();
    }
}
