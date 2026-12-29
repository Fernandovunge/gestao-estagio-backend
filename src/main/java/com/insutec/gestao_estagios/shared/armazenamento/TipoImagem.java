package com.insutec.gestao_estagios.shared.armazenamento;

/** O tipo de uma imagem PNG ou JPEG pelos primeiros bytes (não pelo nome nem pelo que o navegador diz). */
public final class TipoImagem {

    public static final String PNG = "image/png";
    public static final String JPEG = "image/jpeg";

    private TipoImagem() {
    }

    /** "image/png", "image/jpeg" ou null se não for nenhuma das duas. */
    public static String mime(byte[] inicio) {
        if (inicio == null) {
            return null;
        }
        if (comeca(inicio, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return PNG;
        }
        if (comeca(inicio, 0xFF, 0xD8, 0xFF)) {
            return JPEG;
        }
        return null;
    }

    /** A imagem pronta a pôr num {@code <img src>} de HTML (PDF da carta e dos relatórios). */
    public static String dataUri(byte[] imagem) {
        String tipo = mime(imagem);
        return "data:" + (tipo == null ? PNG : tipo) + ";base64," + java.util.Base64.getEncoder().encodeToString(imagem);
    }

    private static boolean comeca(byte[] dados, int... esperado) {
        if (dados.length < esperado.length) {
            return false;
        }
        for (int i = 0; i < esperado.length; i++) {
            if ((dados[i] & 0xFF) != esperado[i]) {
                return false;
            }
        }
        return true;
    }
}
