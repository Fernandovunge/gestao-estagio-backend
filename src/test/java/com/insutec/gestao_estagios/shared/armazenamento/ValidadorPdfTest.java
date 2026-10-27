package com.insutec.gestao_estagios.shared.armazenamento;

import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidadorPdfTest {

    static final byte[] PDF = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    private static MockMultipartFile ficheiro(String nome, String tipo, byte[] conteudo) {
        return new MockMultipartFile("ficheiro", nome, tipo, conteudo);
    }

    @Test
    void aceitaPdfVerdadeiro() {
        assertThatCode(() -> ValidadorPdf.validar(ficheiro("cv.pdf", "application/pdf", PDF)))
                .doesNotThrowAnyException();
    }

    @Test
    void rejeitaFicheiroVazio() {
        assertThatThrownBy(() -> ValidadorPdf.validar(ficheiro("cv.pdf", "application/pdf", new byte[0])))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O ficheiro está vazio.");
    }

    @Test
    void rejeitaConteudoQueNaoEhPdfMesmoComNomeETipoDePdf() {
        byte[] gif = "GIF89a....".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> ValidadorPdf.validar(ficheiro("cv.pdf", "application/pdf", gif)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só são aceites ficheiros PDF.");
    }

    @Test
    void rejeitaPdfEnviadoComOutroTipo() {
        assertThatThrownBy(() -> ValidadorPdf.validar(ficheiro("cv.png", "image/png", PDF)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só são aceites ficheiros PDF.");
    }
}
