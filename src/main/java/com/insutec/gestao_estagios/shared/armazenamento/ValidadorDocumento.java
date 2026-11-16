package com.insutec.gestao_estagios.shared.armazenamento;

import java.nio.charset.StandardCharsets;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Aceita PDF ou Word (.docx), confirmando o conteúdo e não só o nome: um .docx é um ZIP
 * com a entrada word/document.xml. O .doc antigo não é aceite.
 */
public final class ValidadorDocumento {

    public static final String PDF = "application/pdf";
    public static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String GENERICO = "application/octet-stream";
    private static final String MENSAGEM = "Só são aceites ficheiros PDF ou Word (.docx).";

    private ValidadorDocumento() {
    }

    /** Devolve o tipo de conteúdo verificado (PDF ou DOCX). */
    public static String tipo(MultipartFile ficheiro) {
        if (ficheiro == null || ficheiro.isEmpty()) {
            throw new RegraNegocioException("O ficheiro está vazio.");
        }
        String declarado = ficheiro.getContentType();
        if (PDF.equalsIgnoreCase(declarado)) {
            try {
                ValidadorPdf.validar(ficheiro);
            } catch (RegraNegocioException e) {
                // "Não é PDF" passa a "PDF ou Word"; um PDF danificado ou com senha mantém a sua mensagem.
                if ("Só são aceites ficheiros PDF.".equals(e.getMessage())) {
                    throw new RegraNegocioException(MENSAGEM);
                }
                throw e;
            }
            return PDF;
        }
        if (DOCX.equalsIgnoreCase(declarado) && ehDocx(ficheiro)) {
            return DOCX;
        }
        // Alguns browsers enviam um tipo genérico: decide-se pelo conteúdo.
        if (declarado == null || declarado.isBlank() || GENERICO.equalsIgnoreCase(declarado)) {
            if (comecaPorPdf(ficheiro)) {
                ValidadorPdf.validarEstrutura(ficheiro);
                return PDF;
            }
            if (ehDocx(ficheiro)) {
                return DOCX;
            }
        }
        throw new RegraNegocioException(MENSAGEM);
    }

    private static boolean comecaPorPdf(MultipartFile ficheiro) {
        try (InputStream entrada = ficheiro.getInputStream()) {
            byte[] inicio = entrada.readNBytes(5);
            return new String(inicio, StandardCharsets.US_ASCII).equals("%PDF-");
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean ehDocx(MultipartFile ficheiro) {
        try (InputStream entrada = ficheiro.getInputStream(); ZipInputStream zip = new ZipInputStream(entrada)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if ("word/document.xml".equals(e.getName())) {
                    return true;
                }
            }
            return false;
        } catch (IOException | IllegalArgumentException ex) {
            return false;
        }
    }
}
