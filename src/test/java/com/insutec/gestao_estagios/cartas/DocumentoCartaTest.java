package com.insutec.gestao_estagios.cartas;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.insutec.gestao_estagios.cartas.documento.CodigoQr;
import com.insutec.gestao_estagios.cartas.documento.DocumentoCarta;
import com.insutec.gestao_estagios.cartas.modelo.DadosCarta;
import com.insutec.gestao_estagios.cartas.service.CartaConfiguracaoService;
import com.insutec.gestao_estagios.relatorios.documento.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.documento.ModeloDocumento;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentoCartaTest {

    private static final byte[] PNG = CodigoQr.png("x", 40);

    private static DadosCarta dados() {
        return new DadosCarta("UNITEL S.A.", "Departamento de Tecnologias da Informação", LocalDate.parse("2026-12-06"),
                List.of("Primeiro parágrafo.", "Neste âmbito, vimos apresentar Ana <Lemos>."), "MSc.", "Rui Neto",
                "Coordenador dos Cursos das Engenharias", PNG, PNG, PNG, "Instituto Superior Politécnico de Ciências e Tecnologias",
                "CE-2026-0042", "7KQ4-M2XD-9PTA", "https://estagios.insutec.ao/verificar-carta/7KQ4-M2XD-9PTA");
    }

    @Test
    void textoInicialNeutro() {
        assertThat(CartaConfiguracaoService.TEXTO_INICIAL).contains("vimos apresentar {estudante}, estudante matriculado(a)")
                .contains("{duracao_horas} horas").contains("{orientador}").contains("{email_orientador}").doesNotContain("o Professor");
    }

    @Test
    void campoDesconhecido400() {
        assertThatThrownBy(() -> CartaConfiguracaoService.validar("Olá {nome} e {curso}."))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getReason())
                        .startsWith("Campo desconhecido: {nome}. Campos válidos: {curso}, {estudante}"));
        CartaConfiguracaoService.validar(CartaConfiguracaoService.TEXTO_INICIAL);
    }

    @Test
    void preencherCampos() {
        assertThat(CartaConfiguracaoService.preencher("Curso de {curso}, {curso}; {estudante}.\n\nNovo.",
                Map.of("curso", "Engenharia Informática", "estudante", "Ana")))
                .containsExactly("Curso de Engenharia Informática, Engenharia Informática; Ana.", "Novo.");
    }

    @Test
    void html() {
        String html = new DocumentoCarta(new ConversorPdf()).html(dados());
        assertThat(html).contains("À Direção do").contains("Departamento de Tecnologias da Informação").contains("da UNITEL S.A.")
                .contains("Assunto: Solicitação de Estágio Académico").contains("Ilustríssimo Senhor(a),")
                .contains("vimos apresentar Ana &lt;Lemos&gt;.").contains("Com os votos de mais elevada estima e consideração.")
                .contains("Luanda, aos 6 de dezembro de 2026").contains("MSc. Rui Neto").contains("Coordenador dos Cursos das Engenharias")
                .contains("CE-2026-0042").contains("7KQ4-M2XD-9PTA").contains("https://estagios.insutec.ao/verificar-carta/7KQ4-M2XD-9PTA");
        assertThat(html.split("<img src=\"data:image/png;base64,", -1)).hasSize(5);
    }

    @Test
    void oRodapeTemOLugarDosContactosDaInstituicao() {
        String html = new DocumentoCarta(new ConversorPdf()).html(dados());
        assertThat(html).contains("7KQ4-M2XD-9PTA" + ModeloDocumento.LUGAR_CONTACTOS);
    }

    @Test
    void coresDoInsutec() {
        String html = new DocumentoCarta(new ConversorPdf()).html(dados());
        assertThat(html).contains("color: #10437e").doesNotContain("#103e7e").doesNotContain("#173f46").doesNotContain("#1c2629");
    }

    @Test
    void semLogotipoUsaONome() {
        DadosCarta d = dados();
        DadosCarta sem = new DadosCarta(d.entidade(), d.destinatario(), d.data(), d.paragrafos(), d.signatarioTitulo(), d.signatarioNome(),
                d.signatarioCargo(), d.assinatura(), d.carimbo(), null, d.instituicao(), d.numero(), d.codigo(), d.url());
        assertThat(new DocumentoCarta(new ConversorPdf()).html(sem)).contains("Instituto Superior Politécnico de Ciências e Tecnologias");
    }

    @Test
    void pdf() {
        assertThat(new String(new DocumentoCarta(new ConversorPdf()).pdf(dados()), 0, 5)).isEqualTo("%PDF-");
    }

    @Test
    void qrLegivel() throws Exception {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(CodigoQr.png("https://estagios.insutec.ao/verificar-carta/7KQ4-M2XD-9PTA", 300)));
        int[] px = img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
        String lido = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(img.getWidth(), img.getHeight(), px))))
                .getText();
        assertThat(lido).isEqualTo("https://estagios.insutec.ao/verificar-carta/7KQ4-M2XD-9PTA");
    }
}
