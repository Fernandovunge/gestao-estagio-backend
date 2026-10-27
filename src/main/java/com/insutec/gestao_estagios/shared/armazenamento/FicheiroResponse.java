package com.insutec.gestao_estagios.shared.armazenamento;

import java.time.Instant;

public record FicheiroResponse(Long id, String nomeOriginal, long tamanhoBytes, Instant criadoEm) {

    public static FicheiroResponse de(Ficheiro ficheiro) {
        return ficheiro == null ? null : new FicheiroResponse(
                ficheiro.getId(), ficheiro.getNomeOriginal(),
                ficheiro.getTamanhoBytes(), ficheiro.getCriadoEm());
    }
}
