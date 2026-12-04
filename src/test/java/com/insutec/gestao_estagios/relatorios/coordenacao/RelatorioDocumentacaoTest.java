package com.insutec.gestao_estagios.relatorios.coordenacao;

import com.insutec.gestao_estagios.relatorios.base.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.base.EscritorExcel;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosDocumentacao.Documentacao;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosDocumentacao.LinhaDocumentacao;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RelatorioDocumentacaoTest {

    private static final Ambito AMBITO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null);

    private static final Documentacao DOC = new Documentacao(List.of("Bilhete de identidade", "Currículo"), List.of(
            new LinhaDocumentacao("N1", "Ana", "Engenharia Informática", List.of("Validado", "Por validar"), "Formalizado", "—"),
            new LinhaDocumentacao("N2", "Bruno", "Engenharia Informática", List.of("Rejeitado", "—"), "Por formalizar", "—"),
            new LinhaDocumentacao("N3", "Carla", "Gestão", List.of("Validado", "Validado"), "Formalizado", "Em falta")));

    private static RelatorioDocumentacao relatorio(Documentacao d) {
        DadosDocumentacao dados = mock(DadosDocumentacao.class);
        when(dados.recolher(any())).thenReturn(d);
        return new RelatorioDocumentacao(dados, new ConversorPdf(), new EscritorExcel());
    }

    @Test
    void html() {
        String html = relatorio(DOC).html(AMBITO);
        assertThat(html).contains("RC-D-2026-12").contains("Controlo de Documentação").contains("A4 landscape")
                .contains("1. Síntese").contains("2. Por estudante").contains("3. Por tipo de documento")
                .contains("<th>Bilhete de identidade</th>").contains("<th>Currículo</th>").contains("<th>Plano de atividades</th>")
                .contains("<th>Relatório final</th>")
                .contains("<td class=\"alerta\">Rejeitado</td>").contains("<td class=\"alerta\">Em falta</td>")
                .contains("Dos três estudantes, nenhum tem a documentação em dia e dois têm documentos rejeitados ou em falta. "
                        + "Há um documento por validar.")
                // Por tipo: Bilhete 2 validados, 0 por validar, 1 rejeitado, 0 em falta.
                .contains("<td>Bilhete de identidade</td><td class=\"n\">2</td><td class=\"n\">0</td><td class=\"n\">1</td><td class=\"n\">0</td>")
                .contains("<td>Currículo</td><td class=\"n\">1</td><td class=\"n\">1</td><td class=\"n\">0</td><td class=\"n\">0</td>");
    }

    @Test
    void semEstudantes() {
        assertThat(relatorio(new Documentacao(List.of(), List.of())).html(AMBITO))
                .contains("No ano letivo 2026/2027 não há estudantes a acompanhar.");
    }

    @Test
    void excel() throws Exception {
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(relatorio(DOC).xlsx(AMBITO)))) {
            assertThat(wb.getSheets().map(Sheet::getName).toList()).containsExactly("Estudantes", "Por documento");
        }
        assertThat(relatorio(DOC).pdf(AMBITO)).isNotEmpty();
    }
}
