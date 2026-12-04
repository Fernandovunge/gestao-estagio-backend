package com.insutec.gestao_estagios.relatorios.documento;

import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EscritorExcelTest {

    @Test
    void folhaComCabecalhoENumeros() throws Exception {
        Tabela t = new Tabela(List.of(new Tabela.Coluna("Estagiário", false), new Tabela.Coluna("Candidaturas", true),
                new Tabela.Coluna("Assiduidade", true), new Tabela.Coluna("Atividades", true)),
                List.of(List.of(Tabela.Celula.de("João"), Tabela.Celula.de("12"), Tabela.Celula.de("95 %"), Tabela.Celula.de("4 / 4"))));
        byte[] xlsx = new EscritorExcel().escrever(List.of(new EscritorExcel.Folha("Estágios: [em curso]", "Relatório de Teste",
                List.<String[]>of(new String[]{"Período", "23 a 29 nov. 2026"}), t)));

        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet folha = wb.getFirstSheet();
            assertThat(folha.getName()).isEqualTo("Estágios em curso");
            List<Row> linhas = folha.read();
            assertThat(linhas.get(0).getCellText(0)).isEqualTo("Relatório de Teste");
            Row cabecalho = linhas.stream().filter(r -> "Estagiário".equals(r.getCellText(0))).findFirst().orElseThrow();
            Row dados = linhas.stream().filter(r -> r.getRowNum() == cabecalho.getRowNum() + 1).findFirst().orElseThrow();
            assertThat(dados.getCell(1).asNumber()).isEqualByComparingTo(new BigDecimal("12"));
            assertThat(dados.getCell(2).asNumber()).isEqualByComparingTo(new BigDecimal("0.95"));
            assertThat(dados.getCellText(3)).isEqualTo("4 / 4");
        }
    }

    @Test
    void corDoCabecalho() throws Exception {
        Tabela t = new Tabela(List.of(new Tabela.Coluna("Estudante", false)), List.of(List.of(Tabela.Celula.de("Ana"))));
        List<EscritorExcel.Folha> folhas = List.of(new EscritorExcel.Folha("F", "T", List.of(), t));

        assertThat(estilos(new EscritorExcel().escrever(folhas))).contains("173F46").doesNotContain("1D4ED8");
        assertThat(estilos(new EscritorExcel().escrever(folhas, Cores.COORDENACAO))).contains("1D4ED8").doesNotContain("173F46");
    }

    private static String estilos(byte[] xlsx) throws Exception {
        java.nio.file.Path f = java.nio.file.Files.createTempFile("cor", ".xlsx");
        try {
            java.nio.file.Files.write(f, xlsx);
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(f.toFile())) {
                return new String(zip.getInputStream(zip.getEntry("xl/styles.xml")).readAllBytes(),
                        java.nio.charset.StandardCharsets.UTF_8).toUpperCase();
            }
        } finally {
            java.nio.file.Files.deleteIfExists(f);
        }
    }
}
