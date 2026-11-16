package com.insutec.gestao_estagios.shared.armazenamento;

import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Aceita só PDF: confirma o tipo declarado e também o conteúdo, porque
 * um ficheiro qualquer pode ser renomeado para .pdf. Abre o PDF (só a estrutura, sem desenhar
 * nem extrair o texto) para recusar logo os danificados, os protegidos por senha e os sem páginas.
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
        validarEstrutura(ficheiro);
    }

    /**
     * Se as primeiras páginas têm texto selecionável. Um PDF digitalizado (só imagem) não tem:
     * aceita-se, mas a compatibilidade não pode usar o seu conteúdo. Em caso de dúvida, responde que tem.
     */
    public static boolean temTexto(MultipartFile ficheiro) {
        try (InputStream entrada = ficheiro.getInputStream();
             PDDocument documento = Loader.loadPDF(new RandomAccessReadBuffer(entrada))) {
            PDFTextStripper leitor = new PDFTextStripper();
            leitor.setStartPage(1);
            leitor.setEndPage(Math.min(2, documento.getNumberOfPages()));
            return !leitor.getText(documento).isBlank();
        } catch (IOException | RuntimeException ex) {
            return true;
        }
    }

    /** Abre o PDF para confirmar que está inteiro, sem senha de abertura e com páginas. */
    static void validarEstrutura(MultipartFile ficheiro) {
        try (InputStream entrada = ficheiro.getInputStream();
             PDDocument documento = Loader.loadPDF(new RandomAccessReadBuffer(entrada))) {
            if (documento.getNumberOfPages() == 0) {
                throw new RegraNegocioException("O PDF não tem páginas.");
            }
        } catch (InvalidPasswordException ex) {
            throw new RegraNegocioException("O PDF está protegido por senha; envie uma versão sem senha.");
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof RegraNegocioException regra) {
                throw regra;
            }
            throw new RegraNegocioException("O PDF está danificado ou incompleto.");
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
