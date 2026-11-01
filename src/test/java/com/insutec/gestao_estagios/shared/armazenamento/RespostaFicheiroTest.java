package com.insutec.gestao_estagios.shared.armazenamento;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;

import static org.assertj.core.api.Assertions.assertThat;

class RespostaFicheiroTest {

    private static Ficheiro ficheiro(String nome, String tipo) {
        Ficheiro f = new Ficheiro();
        f.setNomeOriginal(nome);
        f.setTipoConteudo(tipo);
        return f;
    }

    @Test
    void pdfAbreNoBrowser() {
        var r = RespostaFicheiro.documento(ficheiro("regulamento.pdf", ValidadorDocumento.PDF), new ByteArrayResource(new byte[1]));
        assertThat(r.getHeaders().getContentType().toString()).isEqualTo("application/pdf");
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).startsWith("inline");
    }

    @Test
    void wordDescarregaComOTipoCerto() {
        var r = RespostaFicheiro.documento(ficheiro("modelo.docx", ValidadorDocumento.DOCX), new ByteArrayResource(new byte[1]));
        assertThat(r.getHeaders().getContentType().toString()).isEqualTo(ValidadorDocumento.DOCX);
        assertThat(r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");
    }
}
