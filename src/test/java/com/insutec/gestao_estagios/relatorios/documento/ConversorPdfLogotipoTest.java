package com.insutec.gestao_estagios.relatorios.documento;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** O logótipo da instituição entra no cabeçalho de todos os relatórios em PDF, num só sítio: o conversor. */
class ConversorPdfLogotipoTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2};

    private static String cabecalho() {
        return new ModeloDocumento(Cores.INSUTEC, "Coordenação de Estágios", "RC", "Título", List.of(), "R").html();
    }

    @Test
    void oCabecalhoTemOLugarDoLogotipo() {
        assertThat(cabecalho()).contains(ModeloDocumento.LUGAR_LOGOTIPO);
    }

    @Test
    void comLogotipo_entraAImagemComOTipoCerto() {
        assertThat(new ConversorPdf(() -> PNG).comLogotipo(cabecalho()))
                .contains("<img class=\"logotipo\" src=\"data:image/png;base64,").doesNotContain(ModeloDocumento.LUGAR_LOGOTIPO);
        assertThat(new ConversorPdf(() -> JPG).comLogotipo(cabecalho())).contains("data:image/jpeg;base64,");
    }

    @Test
    void semLogotipo_oCabecalhoFicaComoAntes() {
        String html = new ConversorPdf().comLogotipo(cabecalho());
        assertThat(html).doesNotContain(ModeloDocumento.LUGAR_LOGOTIPO).doesNotContain("<img");
        assertThat(new ConversorPdf(() -> null).comLogotipo(cabecalho())).doesNotContain("<img");
    }
}
