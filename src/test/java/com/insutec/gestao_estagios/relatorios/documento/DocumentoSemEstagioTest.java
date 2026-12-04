package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioSemEstagioService;

import com.insutec.gestao_estagios.relatorios.service.RelatorioSemEstagioService.LinhaAlerta;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentoSemEstagioTest {

    private static final Ambito DEPOIS = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", "2026-11-15", null, null);
    private static final Ambito ANTES = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", "2027-01-15", null, null);
    private static final Ambito SEM_ETAPA = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null);

    private static final List<LinhaAlerta> LINHAS = List.of(
            new LinhaAlerta("N1", "Ana", "Engenharia Informática", "Documentos rejeitados", 0, Instant.parse("2026-11-02T08:00:00Z")),
            new LinhaAlerta("N2", "Bia", "Engenharia Informática", "Sem candidaturas", 0, null),
            new LinhaAlerta("N3", "Gil", "Gestão de Empresas", "Sem candidaturas", 0, null));

    private static DocumentoSemEstagio relatorio(List<LinhaAlerta> linhas) {
        RelatorioSemEstagioService dados = mock(RelatorioSemEstagioService.class);
        when(dados.recolher(any())).thenReturn(linhas);
        return new DocumentoSemEstagio(dados, new ConversorPdf(), new EscritorExcel());
    }

    @Test
    void depoisDaPreparacao() {
        String html = relatorio(LINHAS).html(DEPOIS);

        assertThat(html).contains("RC-A-2026-12").contains("Estudantes sem Estágio")
                .contains("Há 3 estudantes sem estágio desde o início da Preparação dos estágios (15 nov. 2026).")
                .contains("2. Estudantes em alerta").contains("3. Por motivo")
                .contains("<td class=\"alerta\">Documentos rejeitados</td>").contains("2 nov. 2026");
        String porMotivo = html.substring(html.indexOf("3. Por motivo"));
        assertThat(porMotivo).contains("<td>Sem candidaturas</td><td class=\"n\">2</td>").doesNotContain("Documentos por validar");
    }

    @Test
    void semEtapa() {
        assertThat(relatorio(LINHAS).html(SEM_ETAPA)).contains("desde o início do ano letivo (1 out. 2026)");
    }

    @Test
    void nenhum() {
        assertThat(relatorio(List.of()).html(DEPOIS))
                .contains("Não há estudantes sem estágio desde o início da Preparação dos estágios (15 nov. 2026).")
                .doesNotContain("2. Estudantes em alerta");
    }

    @Test
    void antesDaPreparacao() {
        assertThat(relatorio(List.of()).html(ANTES))
                .contains("A etapa de Preparação dos estágios começa a 15 jan. 2027; ainda não há estudantes em alerta.");
    }

    @Test
    void pdfEExcel() throws Exception {
        assertThat(new String(relatorio(LINHAS).pdf(DEPOIS), 0, 4)).isEqualTo("%PDF");
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(relatorio(LINHAS).xlsx(DEPOIS)))) {
            assertThat(wb.getSheets().map(Sheet::getName).toList()).containsExactly("Estudantes", "Por motivo");
        }
    }

    private static final String NOTA_ANO_PASSADO = "O ano letivo já terminou: os motivos ligados aos documentos mostram a situação à "
            + "data de emissão, não a do fim do ano.";

    @Test
    void anoPassadoTemNotaSobreOsDocumentos() {
        Ambito passado = DadosCoordenacao.ambito(1, 7, "2025-10-01", "2026-07-31", "2025-11-15", null, null);
        assertThat(relatorio(LINHAS).html(passado)).contains(NOTA_ANO_PASSADO);
        assertThat(relatorio(LINHAS).html(DEPOIS)).doesNotContain(NOTA_ANO_PASSADO);
    }
}
