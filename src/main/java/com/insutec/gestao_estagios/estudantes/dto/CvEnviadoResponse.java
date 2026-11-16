package com.insutec.gestao_estagios.estudantes.dto;

import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;

import java.time.Instant;

/**
 * O CV enviado (os mesmos campos de FicheiroResponse) e se não tem texto selecionável
 * (ex.: digitalizado): nesse caso a compatibilidade não usa o CV, e o estudante é avisado.
 */
public record CvEnviadoResponse(Long id, String nomeOriginal, long tamanhoBytes, Instant criadoEm, boolean semTexto) {

    public static CvEnviadoResponse de(Ficheiro f, boolean semTexto) {
        return new CvEnviadoResponse(f.getId(), f.getNomeOriginal(), f.getTamanhoBytes(), f.getCriadoEm(), semTexto);
    }
}
