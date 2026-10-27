package com.insutec.gestao_estagios.shared.armazenamento;

import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Aceita só PDF: confirma o tipo declarado e também o conteúdo, porque
 * um ficheiro qualquer pode ser renomeado para .pdf.
 */
public final class ValidadorPdf {

    private static final byte[] ASSINATURA = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private ValidadorPdf() {
    }

    public static void validar(MultipartFile ficheiro) {
        if (ficheiro == null || ficheiro.isEmpty()) {
            throw new RegraNegocioException("O ficheiro está vazio.");
        }

        if (!"application/pdf".equalsIgnoreCase(ficheiro.getContentType())
                || !comecaPorAssinatura(ficheiro)) {
            throw new RegraNegocioException("Só são aceites ficheiros PDF.");
        }
    }

    private static boolean comecaPorAssinatura(MultipartFile ficheiro) {
        try (InputStream entrada = ficheiro.getInputStream()) {
            return Arrays.equals(entrada.readNBytes(ASSINATURA.length), ASSINATURA);
        } catch (IOException ex) {
            return false;
        }
    }
}
