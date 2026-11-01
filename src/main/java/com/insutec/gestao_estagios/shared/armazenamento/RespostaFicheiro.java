package com.insutec.gestao_estagios.shared.armazenamento;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

public final class RespostaFicheiro {

    private RespostaFicheiro() {
    }

    /** PDF para abrir no browser (inline) com o nome original. */
    public static ResponseEntity<Resource> pdf(Ficheiro ficheiro, Resource conteudo) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(ficheiro.getNomeOriginal(), StandardCharsets.UTF_8)
                        .build().toString())
                .body(conteudo);
    }

    /** PDF abre no browser; Word (.docx) descarrega, com o tipo gravado. */
    public static ResponseEntity<Resource> documento(Ficheiro ficheiro, Resource conteudo) {
        if (ValidadorDocumento.PDF.equals(ficheiro.getTipoConteudo())) {
            return pdf(ficheiro, conteudo);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(ficheiro.getTipoConteudo()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(ficheiro.getNomeOriginal(), StandardCharsets.UTF_8)
                        .build().toString())
                .body(conteudo);
    }
}
