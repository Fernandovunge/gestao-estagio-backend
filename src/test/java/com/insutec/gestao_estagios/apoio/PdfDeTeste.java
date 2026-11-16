package com.insutec.gestao_estagios.apoio;

import java.nio.charset.StandardCharsets;

/** Um PDF mínimo verdadeiro (uma página) para os testes: passa a validação de estrutura. */
public final class PdfDeTeste {

    public static final byte[] VALIDO = ("%PDF-1.4\n"
            + "1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n"
            + "2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n"
            + "3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 612 792]>>endobj\n"
            + "trailer<</Root 1 0 R>>\n%%EOF\n").getBytes(StandardCharsets.US_ASCII);

    private PdfDeTeste() {
    }
}
