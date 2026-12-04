package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioDocumentacaoService;

import com.insutec.gestao_estagios.relatorios.service.RelatorioDocumentacaoService.Documentacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioDocumentacaoService.LinhaDocumentacao;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentoDocumentacaoTest {

    private static final Ambito AMBITO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null);

    private static final Documentacao DOC = new Documentacao(List.of("Bilhete de identidade", "Currículo"), List.of(
            new LinhaDocumentacao("N1", "Ana", "Engenharia Informática", List.of("Validado", "Por validar"), "Formalizado", "—"),
            new LinhaDocumentacao("N2", "Bruno", "Engenharia Informática", List.of("Rejeitado", "—"), "Por formalizar", "—"),
            new LinhaDocumentacao("N3", "Carla", "Gestão", List.of("Validado", "Validado"), "Formalizado", "Em falta")));

    private static DocumentoDocumentacao relatorio(Documentacao d) {
        RelatorioDocumentacaoService dados = mock(RelatorioDocumentacaoService.class);
        when(dados.recolher(any())).thenReturn(d);
        return new DocumentoDocumentacao(dados, new ConversorPdf(), new EscritorExcel());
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
