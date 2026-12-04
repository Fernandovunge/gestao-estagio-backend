package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.Carga;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.CursoOrientadores;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.Orientadores;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.PendenciaOrientador;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentoOrientadoresTest {

    private static final Ambito NOVEMBRO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null)
            .comMes(YearMonth.of(2026, 11));

    private static final Orientadores ORIENTADORES = new Orientadores(16, 70, 15, 2, 3, 1, new BigDecimal("4.2"),
            List.of(new Carga("Luísa Neto", "Informática", 7, 2, 2, 2, true, new BigDecimal("6.5")),
                    new Carga("Isabel Dombele", null, 4, 1, 0, 0, false, null)),
            List.of(new PendenciaOrientador("Luísa Neto", "Relatório final por classificar", "Paulo Dala", 9, true),
                    new PendenciaOrientador("Ana Paím", "Horário de estágio externo por confirmar", "Mauro Kiala", 3, false)),
            List.of(new CursoOrientadores("Engenharia Informática", 5, 30, 1), new CursoOrientadores("Gestão de Empresas", 4, 13, 0)));

    private static DocumentoOrientadores relatorio(Orientadores o) {
        RelatorioOrientadoresService dados = mock(RelatorioOrientadoresService.class);
        when(dados.recolher(any())).thenReturn(o);
        return new DocumentoOrientadores(dados, new ConversorPdf(), new EscritorExcel());
    }

    @Test
    void html() {
        String html = relatorio(ORIENTADORES).html(NOVEMBRO);
        assertThat(html).contains("RC-O-2026-11").contains("Relatório de Professores-Orientadores").contains("1. Síntese")
                .contains("2. Carga e acompanhamento por orientador").contains("3. Pendências por orientador").contains("4. Distribuição por curso")
                .contains("Estão ativos 16 professores-orientadores. Acompanham-se 70 estágios (média de 4,4 por orientador ativo). "
                        + "2 estágios aguardam a atribuição de orientador. Encontram-se 3 relatórios finais por classificar, dos quais "
                        + "1 há mais de sete dias. O tempo médio de classificação no período foi de 4,2 dias.")
                .contains("<td>Luísa Neto</td><td>Informática</td><td class=\"n\">7</td><td class=\"n\">2</td><td class=\"n\">2</td>"
                        + "<td class=\"n alerta\">2</td><td class=\"n\">6,5 dias</td>")
                .contains("<td>Isabel Dombele</td><td>—</td>").contains("<td class=\"n\">—</td>")
                .contains("<td>3.1</td><td>Luísa Neto</td><td>Relatório final por classificar</td><td>Paulo Dala</td><td class=\"alerta\">9 dias</td>")
                .contains("<td class=\"n\">6,0</td>").contains("<td class=\"n alerta\">1</td>")
                .contains("<td>Total</td><td class=\"n\">15</td><td class=\"n\">43</td><td class=\"n\">2,9</td><td class=\"n\">1</td>");
    }

    @Test
    void vazio() {
        Orientadores vazio = new Orientadores(0, 0, 0, 1, 0, 0, null, List.of(), List.of(), List.of(new CursoOrientadores("Gestão", 0, 0, 1)));
        assertThat(relatorio(vazio).html(NOVEMBRO))
                .contains("Não há professores-orientadores ativos. 1 estágio aguarda a atribuição de orientador. Não há relatórios finais por classificar.")
                .contains("Não há orientadores no âmbito escolhido.").contains("Não há pendências dos orientadores.");
    }

    @Test
    void excelEPdf() throws Exception {
        DocumentoOrientadores r = relatorio(ORIENTADORES);
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(r.xlsx(NOVEMBRO)))) {
            assertThat(wb.getSheets().map(Sheet::getName).toList()).containsExactly("Por orientador", "Pendências", "Por curso");
        }
        assertThat(new String(r.pdf(NOVEMBRO), 0, 5)).isEqualTo("%PDF-");
        assertThat(r.mensal()).isTrue();
        assertThat(r.soPdf()).isFalse();
    }
}
