package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.documento.FonteIdentidade.DadosIdentidade;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * O logótipo, o nome e os contactos da instituição entram em todos os PDF num só sítio: o conversor troca os lugares
 * marcados pelo modelo (cabeçalho e rodapé) pelos dados de agora.
 */
class ConversorPdfIdentidadeTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2};

    private static String documento() {
        return new ModeloDocumento(Cores.INSUTEC, "Coordenação de Estágios", "RC", "Título", List.of(), "Rodapé do relatório").html();
    }

    private static ConversorPdf com(byte[] logo, String nome, String contactos) {
        return new ConversorPdf(() -> new DadosIdentidade(logo, nome, contactos));
    }

    @Test
    void oModeloMarcaOsLugares() {
        assertThat(documento()).contains(ModeloDocumento.LUGAR_LOGOTIPO, ModeloDocumento.LUGAR_NOME, ModeloDocumento.LUGAR_CONTACTOS_RODAPE);
    }

    @Test
    void comLogotipo_entraAImagemComOTipoCerto() {
        assertThat(com(PNG, "X", "").comIdentidade(documento()))
                .contains("<img class=\"logotipo\" src=\"data:image/png;base64,").doesNotContain(ModeloDocumento.LUGAR_LOGOTIPO);
        assertThat(com(JPG, "X", "").comIdentidade(documento())).contains("data:image/jpeg;base64,");
    }

    @Test
    void oNomeEOsContactosSaoOsDaInstituicao_escapados() {
        String html = com(null, "Instituto <Teste> — IT", "geral@it.ao · +244 923 456 789").comIdentidade(documento());
        assertThat(html).contains("<div class=\"instituicao\">Instituto &lt;Teste&gt; — IT</div>")
                .contains("Rodapé do relatório · geral@it.ao · +244 923 456 789")
                .doesNotContain(ModeloDocumento.LUGAR_NOME).doesNotContain(ModeloDocumento.LUGAR_CONTACTOS_RODAPE);
    }

    @Test
    void contactosComAspas_naoPartemORodape() {
        String html = com(null, "X", "Rua \"A\"").comIdentidade(documento());
        assertThat(html).contains("Rodapé do relatório · Rua \\\"A\\\"");
    }

    @Test
    void semFonte_ficaONomeDeSempreESemLogotipoNemContactos() {
        String html = new ConversorPdf().comIdentidade(documento());
        assertThat(html).contains("Instituto Superior de Tecnologias e Gestão — INSUTEC").doesNotContain("<img")
                .contains("\"Rodapé do relatório\"");
    }

    @Test
    void htmlSemLugares_ficaIgual() {
        assertThat(com(PNG, "X", "c").comIdentidade("<p>Carta</p>")).isEqualTo("<p>Carta</p>");
    }

    @Test
    void naCarta_osContactosEntramEmHtml() {
        String carta = "<p>Carta</p>" + ModeloDocumento.LUGAR_CONTACTOS;
        assertThat(com(null, "X", "a@b.ao & c").comIdentidade(carta)).isEqualTo("<p>Carta</p><div class=\"contactos\">a@b.ao &amp; c</div>");
        assertThat(com(null, "X", "").comIdentidade(carta)).isEqualTo("<p>Carta</p>");
    }
}
