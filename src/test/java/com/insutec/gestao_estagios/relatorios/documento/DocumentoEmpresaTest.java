package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa;

import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaEstagio;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaMovimento;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaVaga;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.Pendencia;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.Sintese;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentoEmpresaTest {

    private final DocumentoEmpresa documento = new DocumentoEmpresa(new ConversorPdf(), new EscritorExcel());

    private static final List<LinhaMovimento> MOVIMENTO_ZERO = List.of(
            new LinhaMovimento("Candidaturas recebidas", "0", "0", "0"),
            new LinhaMovimento("Estágios iniciados", "0", "0", "0"),
            new LinhaMovimento("Estágios concluídos", "0", "0", "0"),
            new LinhaMovimento("Estágios interrompidos", "0", "0", "0"),
            new LinhaMovimento("Vagas publicadas / encerradas", "0 / 0", "0 / 0", "0 / 0"));

    private static RelatorioEmpresa relatorio(Sintese s, List<Pendencia> p, List<LinhaEstagio> e, List<LinhaMovimento> m, List<LinhaVaga> v) {
        return new RelatorioEmpresa(164L, "Kianda Tech, Lda.", "5417089321", LocalDate.parse("2026-11-23"), LocalDate.parse("2026-11-29"),
                Instant.parse("2026-11-30T06:00:00Z"), s, p, e, m, v);
    }

    private static List<Pendencia> pendencias() {
        return List.of(new Pendencia("Candidaturas sem resposta (3)", "Vaga Desenvolvimento Web", "Pendentes há 7 dias", true),
                new Pendencia("Oferta de estágio sem resposta do candidato", "Marta Cassule — Redes", "Expira a 1 dez. 2026", true),
                new Pendencia("Estágio em preparação com pendências", "Rui — início a 7 dez.", "8 dias até ao início", false),
                new Pendencia("Registos de diário por validar (4)", "Supervisor(a) Ana Lemos", "Pendentes há 3 dias", false));
    }

    private static List<LinhaEstagio> estagios(int n, int comObservacao) {
        List<LinhaEstagio> l = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            l.add(new LinhaEstagio(i % 2 == 0 ? "Engenharia Informática" : "Gestão de Empresas", "Estagiário " + i,
                    i % 2 == 0 ? "Desenvolvimento Web — Desenvolvimento de software" : "Recursos Humanos", "Ana Lemos",
                    java.time.LocalDate.parse("2026-11-02"), java.time.LocalDate.parse("2027-02-26"), "Em curso",
                    i < comObservacao ? 60.0 : 100.0, i < comObservacao ? "Assiduidade abaixo de 85 %" : "—"));
        }
        return l;
    }

    @Test
    void sinteseComTudo() {
        String html = documento.html(relatorio(new Sintese(6, 2, 1, 1, 4, 2), pendencias(), estagios(6, 1), MOVIMENTO_ZERO,
                List.of(new LinhaVaga("Desenvolvimento Web", "Engenharia Informática", 18, 4, 2, 1, 1))), false);
        assertThat(html).contains("manteve 6 estágios em curso").contains("Assuntos em aberto à data de emissão; a antiguidade e os prazos contam até esse dia.")
                .contains("Iniciaram-se 2 estágios, concluiu-se um e foi interrompido um.")
                .contains("Encontram-se 4 assuntos pendentes de decisão, dos quais 2 com prazo nos próximos sete dias, descritos no ponto 2.")
                .contains("Kianda Tech, Lda. — NIF 5417089321")
                .contains("23 a 29 nov. 2026")
                .contains("30 nov. 2026, 07:00")
                .contains("RS-0164-2026-48")
                .contains("2.1").contains("2.4")
                .contains("5. Situação das vagas abertas");
    }

    @Test
    void empresaSemAtividade() {
        RelatorioEmpresa r = relatorio(new Sintese(0, 0, 0, 0, 0, 0), List.of(), List.of(), MOVIMENTO_ZERO, List.of());
        String html = documento.html(r, false);
        assertThat(html).doesNotContain("Assuntos pendentes").contains("não houve atividade de estágios nem de recrutamento a registar");
        byte[] pdf = documento.pdf(r, false);
        assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    }

    @Test
    void numeracaoSemBuracos() {
        String html = documento.html(relatorio(new Sintese(2, 0, 0, 0, 0, 0), List.of(), estagios(2, 0), MOVIMENTO_ZERO, List.of()), false);
        assertThat(html).contains("2. Estagiários e áreas de estágio").contains("3. Movimento de estágios e recrutamento")
                .doesNotContain("Situação das vagas abertas");
    }

    @Test
    void prioridadeAltaEmDestaque() {
        String html = documento.html(relatorio(new Sintese(0, 0, 0, 0, 1, 0), pendencias().subList(0, 1), List.of(), MOVIMENTO_ZERO,
                List.of()), false);
        assertThat(html).contains("class=\"alerta\">Alta");
    }

    @Test
    void resumidoMostraSoComObservacao() {
        RelatorioEmpresa r = relatorio(new Sintese(10, 0, 0, 0, 0, 0), List.of(), estagios(10, 2), MOVIMENTO_ZERO, List.of());
        String resumido = documento.html(r, true);
        assertThat(resumido).contains("Estagiário 1").doesNotContain("Estagiário 2<").contains("E mais 8 estágios sem observações.");
        assertThat(documento.html(r, false)).contains("Estagiário 9").doesNotContain("E mais");
    }

    @Test
    void xlsxTemQuatroFolhas() throws Exception {
        byte[] xlsx = documento.xlsx(relatorio(new Sintese(6, 2, 1, 1, 4, 2), pendencias(), estagios(3, 1), MOVIMENTO_ZERO,
                List.of(new LinhaVaga("Desenvolvimento Web", "Engenharia Informática", 18, 4, 2, 1, 1))));
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(wb.getSheets().map(Sheet::getName).toList()).containsExactly("Pendentes", "Estágios", "Movimento", "Vagas");
        }
    }

    @Test
    void umaSoTabelaComAAreaEmColuna() {
        String html = documento.html(relatorio(new Sintese(3, 0, 0, 0, 0, 0), List.of(), estagios(3, 1), MOVIMENTO_ZERO,
                List.of(new LinhaVaga("Desenvolvimento Web", "Engenharia Informática", 18, 4, 2, 1, 1))), false);
        String secao = html.substring(html.indexOf("Estagiários e áreas de estágio"), html.indexOf("Movimento de estágios"));
        assertThat(secao.split("<table", -1)).hasSize(2);
        assertThat(secao).doesNotContain("<h3>").contains("<td>Estagiário 0</td><td>Engenharia Informática</td>")
                .contains("<td>Estagiário 1</td><td>Gestão de Empresas</td>");
        assertThat(html).contains("<td>Desenvolvimento Web — Desenvolvimento de software</td>").contains("<td>2 nov. 2026 a 26 fev. 2027</td>")
                .contains("<td>Em curso</td>").contains("<th>Estágio / departamento</th>")
                .doesNotContain("Atividades no prazo").doesNotContain("Diário por validar")
                .contains("<th>Área</th>")
                .contains("Os estagiários do período distribuem-se por 2 áreas: Engenharia Informática (2) e Gestão de Empresas (1).");
    }

    @Test
    void excelTemAAreaEmCadaLinha() throws Exception {
        byte[] xlsx = documento.xlsx(relatorio(new Sintese(3, 0, 0, 0, 0, 0), List.of(), estagios(3, 1), MOVIMENTO_ZERO, List.of()));
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet folha = wb.getSheets().filter(f -> f.getName().equals("Estágios")).findFirst().orElseThrow();
            List<String> textos = folha.read().stream().flatMap(r -> r.stream()).filter(java.util.Objects::nonNull)
                    .map(c -> c.getText()).toList();
            assertThat(textos).contains("Área", "Engenharia Informática", "Gestão de Empresas", "Estágio / departamento");
        }
    }

    @Test
    void sinteseComUmaSoArea() {
        String html = documento.html(relatorio(new Sintese(1, 0, 0, 0, 0, 0), List.of(), estagios(1, 0), MOVIMENTO_ZERO, List.of()), false);
        assertThat(html).contains("O estagiário do período é da área de Engenharia Informática.");
        List<LinhaEstagio> doisDaMesma = List.of(estagios(3, 0).get(0), estagios(3, 0).get(2));
        assertThat(documento.html(relatorio(new Sintese(2, 0, 0, 0, 0, 0), List.of(), doisDaMesma, MOVIMENTO_ZERO, List.of()), false))
                .contains("Os 2 estagiários do período são da área de Engenharia Informática.");
    }
}
