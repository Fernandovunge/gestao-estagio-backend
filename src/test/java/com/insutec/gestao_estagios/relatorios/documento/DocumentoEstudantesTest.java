package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioDocumentacaoService.Documentacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioDocumentacaoService.LinhaDocumentacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.CursoEstudantes;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.Estudantes;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.Resultado;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.Situacao;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentoEstudantesTest {

    private static final Ambito NOVEMBRO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null)
            .comMes(YearMonth.of(2026, 11));

    private static final Estudantes ESTUDANTES = new Estudantes(12, 58,
            List.of(new CursoEstudantes("Engenharia Informática", 64, 12, 22, 30, 4, 0),
                    new CursoEstudantes("Gestão de Empresas", 41, 14, 14, 13, 1, 1)),
            List.of(new Situacao("Carla Nzinga", "20221187", "Engenharia Informática", "Assiduidade de 60 %", LocalDate.parse("2026-11-10"), true),
                    new Situacao("Mauro Kiala", "20220942", "Gestão de Empresas", "Documentos rejeitados (2)", LocalDate.parse("2026-11-18"), false)),
            new Documentacao(List.of("Bilhete de identidade"), List.of(
                    new LinhaDocumentacao("1", "A", "Engenharia Informática", List.of("Validado"), "—", "—"),
                    new LinhaDocumentacao("2", "B", "Engenharia Informática", List.of("Em falta"), "—", "—"))),
            List.of(new Resultado("Engenharia Informática", 4, new BigDecimal("15.2500"), 3, 0)));

    private static DocumentoEstudantes relatorio(Estudantes e) {
        RelatorioEstudantesService dados = mock(RelatorioEstudantesService.class);
        when(dados.recolher(any())).thenReturn(e);
        return new DocumentoEstudantes(dados, new ConversorPdf());
    }

    @Test
    void html() {
        String html = relatorio(ESTUDANTES).html(NOVEMBRO);
        assertThat(html).contains("RC-E-2026-11").contains("Relatório de Estudantes").contains("1. Síntese")
                .contains("2. Situação dos estudantes por curso").contains("3. Estudantes que requerem acompanhamento")
                .contains("4. Situação documental").contains("5. Resultados dos estágios concluídos")
                .contains("Estão inscritos 105 estudantes. Destes, 43 têm estágio atribuído (12 em preparação, 58 em curso), 5 já "
                        + "concluíram o estágio, 1 desistiu do estágio, 36 encontram-se em processo de candidatura e 26 ainda não "
                        + "submeteram qualquer candidatura. A taxa de colocação no ano letivo é de 46 %. 2 estudantes requerem "
                        + "acompanhamento, identificados no ponto 3.")
                .contains("<td class=\"alerta\">Assiduidade de 60 %</td>").contains("10 nov. 2026")
                .contains("<td class=\"n\">53 %</td>").contains("<td>Total</td>")
                .contains("<td>Bilhete de identidade</td><td class=\"n\">1</td><td class=\"n\">0</td><td class=\"n\">0</td><td class=\"n\">1</td>")
                .contains("<td class=\"n\">15,3</td>").contains("Classificação de 14 ou mais").doesNotContain("≥");
    }

    @Test
    void listasVazias() {
        Estudantes vazio = new Estudantes(0, 0, List.of(new CursoEstudantes("Gestão", 1, 1, 0, 0, 0, 0)), List.of(),
                new Documentacao(List.of(), List.of()), List.of());
        String html = relatorio(vazio).html(NOVEMBRO);
        assertThat(html).contains("Está inscrito 1 estudante. Destes, 1 ainda não submeteu qualquer candidatura. "
                        + "A taxa de colocação no ano letivo é de 0 %. Nenhum estudante requer acompanhamento.")
                .contains("A instituição não tem tipos de documento ativos.")
                .contains("Ainda não há estágios avaliados no ano letivo.");
    }

    @Test
    void pdfSoPdfMensal() {
        DocumentoEstudantes r = relatorio(ESTUDANTES);
        assertThat(new String(r.pdf(NOVEMBRO), 0, 5)).isEqualTo("%PDF-");
        assertThat(r.soPdf()).isTrue();
        assertThat(r.mensal()).isTrue();
    }
}
